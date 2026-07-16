import asyncio
import logging
from typing import Dict
from fastapi import FastAPI, HTTPException, Depends, Header
from .config import settings
from .models import MeetingStartRequest, MeetingStopRequest, MeetingState
from .livekit_runner import LiveKitRunner

logger = logging.getLogger(__name__)

app = FastAPI(title="Meeting RTC Worker", version="1.0.0")

# 存储活跃的会议
active_meetings: Dict[int, MeetingState] = {}
active_runners: Dict[int, LiveKitRunner] = {}


async def verify_token(authorization: str = Header(...)):
    """验证内部令牌"""
    if not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Invalid authorization header")

    token = authorization[7:]
    if token != settings.worker_internal_token:
        raise HTTPException(status_code=401, detail="Invalid token")

    return token


@app.get("/health")
async def health_check():
    """健康检查"""
    return {"status": "ok", "active_meetings": len(active_meetings)}


@app.post("/internal/meetings/start")
async def start_meeting(request: MeetingStartRequest, token: str = Depends(verify_token)):
    """启动会议 RTC Worker"""
    meeting_id = request.meetingId

    if meeting_id in active_meetings:
        raise HTTPException(status_code=400, detail="Meeting already running")

    logger.info(f"启动会议 RTC Worker: meeting_id={meeting_id}, room={request.roomName}")

    # 创建会议状态
    meeting_state = MeetingState(
        meeting_id=meeting_id,
        room_name=request.roomName,
        livekit_url=request.livekitUrl,
        worker_token=request.workerToken
    )

    active_meetings[meeting_id] = meeting_state

    # 启动 LiveKit 运行器
    runner = LiveKitRunner(meeting_state)
    active_runners[meeting_id] = runner

    # 异步启动
    asyncio.create_task(_run_meeting(meeting_id, runner))

    return {"status": "started", "meetingId": meeting_id}


@app.post("/internal/meetings/stop")
async def stop_meeting(request: MeetingStopRequest, token: str = Depends(verify_token)):
    """停止会议 RTC Worker — 先排空 ASR 会话再断开 LiveKit"""
    meeting_id = request.meetingId

    if meeting_id not in active_meetings:
        raise HTTPException(status_code=404, detail="Meeting not found")

    logger.info("停止会议 RTC Worker: meeting_id=%d", meeting_id)

    # 先停止音频接收，然后排空 ASR 会话获取尾 final
    runner = active_runners.get(meeting_id)
    if runner is not None:
        try:
            await runner.processor.flush_all()
        except Exception as e:
            logger.error("排空 ASR 会话失败: meeting_id=%d, error=%s", meeting_id, e)
        await runner.stop()
        active_runners.pop(meeting_id, None)

    # 清理会议状态
    active_meetings.pop(meeting_id, None)

    return {"status": "stopped", "meetingId": meeting_id}


async def _run_meeting(meeting_id: int, runner: LiveKitRunner):
    """运行会议"""
    try:
        await runner.start()
    except Exception as e:
        logger.error(f"会议运行异常: meeting_id={meeting_id}, error={e}")
        # 清理
        if meeting_id in active_runners:
            del active_runners[meeting_id]
        if meeting_id in active_meetings:
            del active_meetings[meeting_id]
