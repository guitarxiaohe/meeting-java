import asyncio
import json
import logging
import ssl
from typing import Optional
import certifi
import websockets
from .config import settings

logger = logging.getLogger(__name__)


class FunAsrRealtimeClient:
    """
    Fun-ASR 实时转写客户端

    通过 WebSocket 连接到阿里云 DashScope Fun-ASR 实时 API，
    逐帧发送 PCM 音频数据，接收 partial 和 final 转写事件。
    """

    def __init__(self, asr_session_id: str):
        self._session_id = asr_session_id
        self._ws: Optional[websockets.WebSocketClientProtocol] = None
        self._running = False
        self._stop_requested = False
        self._task_started = False
        self._sequence_no = 0

    async def connect(self) -> bool:
        """建立 WebSocket 连接并发送 run-task 指令"""
        url = settings.fun_asr_ws_url.rstrip("/") + "/"
        headers = {
            "Authorization": f"Bearer {settings.dashscope_api_key}",
        }
        if not settings.dashscope_api_key.startswith("sk-"):
            logger.warning(
                "DashScope API Key 格式异常，实时转写通常需要以 sk- 开头的百炼 API Key"
            )
        ssl_context = ssl.create_default_context(
            cafile=settings.fun_asr_ca_file or certifi.where()
        )
        try:
            ws = await websockets.connect(
                url,
                extra_headers=headers,
                ssl=ssl_context,
                ping_interval=20,
                ping_timeout=10,
            )
            self._ws = ws
            self._stop_requested = False
            run_task_msg = {
                "header": {
                    "action": "run-task",
                    "task_id": self._session_id,
                    "streaming": "duplex",
                },
                "payload": {
                    "task_group": "audio",
                    "task": "asr",
                    "function": "recognition",
                    "model": settings.fun_asr_model,
                    "parameters": {
                        "sample_rate": settings.fun_asr_sample_rate,
                        "format": "pcm",
                    },
                    "input": {},
                },
            }
            await self._ws.send(json.dumps(run_task_msg))

            try:
                raw = await asyncio.wait_for(self._ws.recv(), timeout=10)
            except asyncio.TimeoutError:
                raise RuntimeError("等待 task-started 超时")

            event = json.loads(raw)
            header = event.get("header", {})
            event_name = header.get("event", "")
            if event_name != "task-started":
                raise RuntimeError(
                    f"任务启动失败: event={event_name}, error={header.get('error_message') or event}"
                )

            self._running = True
            self._task_started = True
            logger.info("Fun-ASR 会话已启动: session=%s", self._session_id)
            return True
        except Exception as e:
            logger.error("Fun-ASR 连接失败: session=%s, error=%s", self._session_id, e)
            self._running = False
            self._task_started = False
            if self._ws is not None:
                try:
                    await self._ws.close()
                except Exception:
                    pass
                self._ws = None
            return False

    async def send_audio(self, pcm_bytes: bytes) -> bool:
        """发送 PCM 音频帧"""
        if not self._running or not self._task_started or self._ws is None:
            return False
        try:
            await self._ws.send(pcm_bytes)
            self._sequence_no += 1
            return True
        except Exception as e:
            logger.error("Fun-ASR 发送音频失败: session=%s, error=%s", self._session_id, e)
            self._running = False
            return False

    async def stop(self):
        """发送 finish-task 并等待尾包事件"""
        if self._ws is None or not self._running:
            return
        try:
            finish_task_msg = {
                "header": {
                    "action": "finish-task",
                    "task_id": self._session_id,
                    "streaming": "duplex",
                },
                "payload": {
                    "input": {},
                },
            }
            await self._ws.send(json.dumps(finish_task_msg))
            self._stop_requested = True
            logger.info("Fun-ASR 停止命令已发送: session=%s", self._session_id)
        except Exception as e:
            logger.error("Fun-ASR 停止发送失败: session=%s, error=%s", self._session_id, e)

    async def close(self):
        """关闭 WebSocket 连接"""
        self._running = False
        self._stop_requested = False
        self._task_started = False
        if self._ws is not None:
            try:
                await self._ws.close()
            except Exception:
                pass
            self._ws = None
        logger.info("Fun-ASR 会话已关闭: session=%s", self._session_id)

    async def recv_event(self) -> Optional[dict]:
        """接收下一个转写事件（阻塞）"""
        if self._ws is None or not self._running:
            return None
        try:
            raw = await self._ws.recv()
            event = json.loads(raw)
            header = event.get("header", {})
            event_name = header.get("event", "")
            if event_name == "task-finished":
                self._running = False
                self._task_started = False
            elif event_name == "task-failed":
                logger.error(
                    "Fun-ASR 任务失败: session=%s, code=%s, message=%s",
                    self._session_id,
                    header.get("error_code"),
                    header.get("error_message"),
                )
                self._running = False
                self._task_started = False
            return event
        except websockets.exceptions.ConnectionClosed:
            self._running = False
            self._task_started = False
            return None
        except Exception as e:
            logger.error("Fun-ASR 接收事件异常: session=%s, error=%s", self._session_id, e)
            self._running = False
            self._task_started = False
            return None

    @property
    def is_running(self) -> bool:
        return self._running

    @property
    def session_id(self) -> str:
        return self._session_id


def parse_asr_event(event: dict) -> Optional[dict]:
    """
    解析 Fun-ASR 事件，返回归一化的转写结果。

    Returns:
        {
            "status": "partial" | "final",
            "text": str,
            "is_sentence_end": bool,
        } 或 None
    """
    header = event.get("header", {})
    event_name = header.get("event", "")
    payload = event.get("payload", {})

    if event_name != "result-generated":
        return None

    sentence = payload.get("output", {}).get("sentence", {})
    result = sentence.get("text", "")
    is_sentence_end = sentence.get("sentence_end") is True
    if not result:
        return None

    if is_sentence_end:
        return {"status": "final", "text": result, "is_sentence_end": True}

    return {"status": "partial", "text": result, "is_sentence_end": False}
