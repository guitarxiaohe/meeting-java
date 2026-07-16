import asyncio
import logging
import time
import uuid
from typing import Dict, Optional
from .config import settings
from .models import ParticipantState, MeetingState, AsrSessionState
from .vad import detect_voice
from .chunk_uploader import report_transcript
from .asr_client import FunAsrRealtimeClient, parse_asr_event

logger = logging.getLogger(__name__)

DEFAULT_SAMPLE_RATE = 16000
DEFAULT_SAMPLE_WIDTH = 2
DEFAULT_NUM_CHANNELS = 1
FUN_ASR_FRAME_SAMPLES = int(DEFAULT_SAMPLE_RATE * settings.fun_asr_frame_ms / 1000)
FRAME_BYTES = FUN_ASR_FRAME_SAMPLES * DEFAULT_SAMPLE_WIDTH * DEFAULT_NUM_CHANNELS
FUN_ASR_DRAIN_TIMEOUT_SECONDS = 2.0


def normalize_pcm16le_bytes(audio_data) -> bytes:
    """
    将 LiveKit 音频帧数据显式归一化为 16-bit little-endian PCM 字节流。
    """
    if isinstance(audio_data, memoryview):
        if audio_data.format == "h":
            return audio_data.cast("B").tobytes()
        return audio_data.tobytes()

    if isinstance(audio_data, (bytes, bytearray)):
        return bytes(audio_data)

    if hasattr(audio_data, "tobytes"):
        return audio_data.tobytes()

    return bytes(audio_data)


class ParticipantStreamProcessor:
    """
    Fun-ASR 实时流处理器

    为每个参与者维护独立的 Fun-ASR 会话，流式发送 100ms PCM 帧，
    通过 VAD 控制会话开启和沉默关闭，归一化 partial/final 事件上报。
    """

    def __init__(self, meeting_state: MeetingState):
        self.meeting_state = meeting_state
        self.participants: Dict[str, ParticipantState] = {}
        self._asr_clients: Dict[str, FunAsrRealtimeClient] = {}
        self._asr_tasks: Dict[str, asyncio.Task] = {}
        self._lock = asyncio.Lock()

    async def add_participant(self, identity: str, track_id: str, display_name: str, user_id: Optional[int] = None):
        async with self._lock:
            if identity in self.participants:
                return
            self.participants[identity] = ParticipantState(
                meeting_id=self.meeting_state.meeting_id,
                participant_identity=identity,
                speaker_user_id=user_id,
                speaker_display_name=display_name,
                rtc_track_id=track_id,
                chunk_started_at_ms=int(time.time() * 1000),
                sample_rate=DEFAULT_SAMPLE_RATE,
                num_channels=DEFAULT_NUM_CHANNELS,
                sample_width=DEFAULT_SAMPLE_WIDTH,
            )
            logger.info("添加参与者: %s, display_name=%s", identity, display_name)

    async def remove_participant(self, identity: str):
        await self._drain_and_close_session(identity)
        async with self._lock:
            self.participants.pop(identity, None)
        asr_task = self._asr_tasks.pop(identity, None)
        if asr_task is not None and not asr_task.done():
            asr_task.cancel()
        logger.info("移除参与者: %s", identity)

    async def _ensure_asr_session(self, identity: str):
        """确保参与者有活跃的 ASR 会话"""
        async with self._lock:
            participant = self.participants.get(identity)
            if participant is None:
                return

            if participant.asr_session_state in (AsrSessionState.STARTING, AsrSessionState.STREAMING, AsrSessionState.DRAINING):
                return

            active_client = self._asr_clients.get(identity)
            if active_client is not None and active_client.is_running:
                participant.asr_session_state = AsrSessionState.STREAMING
                return

            asr_session_id = f"{identity}-{uuid.uuid4().hex[:8]}"
            participant.asr_session_state = AsrSessionState.STARTING
            participant.asr_session_id = asr_session_id

        client = FunAsrRealtimeClient(asr_session_id)
        connected = await client.connect()
        if not connected:
            async with self._lock:
                participant = self.participants.get(identity)
                if participant is not None and participant.asr_session_id == asr_session_id:
                    participant.asr_session_state = AsrSessionState.CLOSED
            logger.error("Fun-ASR 会话启动失败: %s", identity)
            return

        async with self._lock:
            participant = self.participants.get(identity)
            if participant is None:
                await client.close()
                return

            if participant.asr_session_id != asr_session_id:
                await client.close()
                return

            self._asr_clients[identity] = client
            participant.asr_session_state = AsrSessionState.STREAMING
            participant.sequence_no += 1
            participant.chunk_started_at_ms = int(time.time() * 1000)

            if identity in self._asr_tasks and not self._asr_tasks[identity].done():
                self._asr_tasks[identity].cancel()
            self._asr_tasks[identity] = asyncio.create_task(
                self._recv_asr_events(identity, client)
            )
        logger.info("Fun-ASR 会话开始: participant=%s, session=%s", identity, asr_session_id)

    async def _drain_and_close_session(self, identity: str):
        """排空并关闭 ASR 会话"""
        client = self._asr_clients.pop(identity, None)
        asr_task = self._asr_tasks.get(identity)
        if client is None:
            return
        try:
            await client.stop()
            if asr_task is not None and not asr_task.done():
                await asyncio.wait_for(asr_task, timeout=FUN_ASR_DRAIN_TIMEOUT_SECONDS)
        except asyncio.TimeoutError:
            logger.warning("等待 Fun-ASR 尾包超时，强制关闭会话: participant=%s", identity)
            if asr_task is not None and not asr_task.done():
                asr_task.cancel()
                await asyncio.gather(asr_task, return_exceptions=True)
        except Exception as e:
            logger.error("Fun-ASR 停止失败: participant=%s, error=%s", identity, e)
        finally:
            await client.close()

        participant = self.participants.get(identity)
        if participant is not None:
            participant.asr_session_state = AsrSessionState.CLOSED
        logger.info("Fun-ASR 会话关闭: participant=%s", identity)

    async def _recv_asr_events(self, identity: str, client: FunAsrRealtimeClient):
        """接收 Fun-ASR 事件并上报"""
        last_reported_partial = ""
        audio_started_at_ms = int(time.time() * 1000)

        try:
            while True:
                event = await client.recv_event()
                if event is None:
                    break

                parsed = parse_asr_event(event)
                if parsed is None:
                    continue

                text = parsed["text"]
                status = parsed["status"]

                if status == "partial" and text != last_reported_partial:
                    last_reported_partial = text
                    await report_transcript(
                        meeting_id=self.meeting_state.meeting_id,
                        participant_identity=identity,
                        speaker_display_name=self.participants.get(identity, ParticipantState(
                            meeting_id=0, participant_identity=identity, speaker_display_name=""
                        )).speaker_display_name,
                        speaker_user_id=self.participants.get(identity).speaker_user_id if identity in self.participants else None,
                        audio_started_at_ms=audio_started_at_ms,
                        audio_ended_at_ms=int(time.time() * 1000),
                        sequence_no=self.participants.get(identity).sequence_no if identity in self.participants else 0,
                        transcript_text=text,
                        status="partial",
                    )

                if status == "final" and text:
                    audio_ended_at_ms = int(time.time() * 1000)
                    participant = self.participants.get(identity)
                    speaker_user_id = participant.speaker_user_id if participant else None
                    speaker_display_name = participant.speaker_display_name if participant else ""
                    sequence_no = participant.sequence_no if participant else 0

                    await report_transcript(
                        meeting_id=self.meeting_state.meeting_id,
                        participant_identity=identity,
                        speaker_display_name=speaker_display_name,
                        speaker_user_id=speaker_user_id,
                        audio_started_at_ms=audio_started_at_ms,
                        audio_ended_at_ms=audio_ended_at_ms,
                        sequence_no=sequence_no,
                        transcript_text=text,
                        status="final",
                    )
                    logger.info("Fun-ASR final: participant=%s, text_len=%d", identity, len(text))
                    audio_started_at_ms = int(time.time() * 1000)
                    last_reported_partial = ""
        except asyncio.CancelledError:
            pass
        except Exception as e:
            logger.error("Fun-ASR 事件接收异常: participant=%s, error=%s", identity, e)

    async def process_audio(
        self,
        identity: str,
        audio_data,
        sample_rate: int = DEFAULT_SAMPLE_RATE,
        num_channels: int = DEFAULT_NUM_CHANNELS,
        samples_per_channel: int = 0,
        sample_width: int = DEFAULT_SAMPLE_WIDTH,
    ):
        """
        流式处理音频数据：缓冲至 ~100ms 帧后直接发送到 Fun-ASR。
        VAD 用于控制 ASR 会话的开启/关闭。
        """
        frame_to_send = None
        should_start_session = False
        should_close_session = False
        silence_ms = 0

        async with self._lock:
            if identity not in self.participants:
                return

            participant = self.participants[identity]
            raw_audio = normalize_pcm16le_bytes(audio_data)
            if not raw_audio:
                return

            if len(raw_audio) % DEFAULT_SAMPLE_WIDTH != 0:
                logger.warning(
                    "忽略非 16-bit 对齐音频帧: participant=%s, bytes=%d, sample_rate=%s, channels=%s",
                    identity,
                    len(raw_audio),
                    sample_rate,
                    num_channels,
                )
                return

            participant.sample_rate = sample_rate or DEFAULT_SAMPLE_RATE
            participant.num_channels = num_channels or DEFAULT_NUM_CHANNELS
            participant.sample_width = sample_width or DEFAULT_SAMPLE_WIDTH

            if not participant.audio_debug_logged:
                participant.audio_debug_logged = True
                logger.info(
                    "首帧音频信息: participant=%s, sample_rate=%s, channels=%s, sample_width=%s, samples_per_channel=%s, bytes=%d",
                    identity,
                    participant.sample_rate,
                    participant.num_channels,
                    participant.sample_width,
                    samples_per_channel,
                    len(raw_audio),
                )

            has_voice = detect_voice(raw_audio, participant.sample_rate, participant.sample_width)

            if has_voice:
                participant.last_voice_at_ms = int(time.time() * 1000)
                participant.voice_detected_in_current_chunk = True

            participant.pcm_buffer.extend(raw_audio)

            # 缓冲区累积到 100ms 帧大小后，发送到 ASR
            if len(participant.pcm_buffer) >= FRAME_BYTES:
                frame_to_send = bytes(participant.pcm_buffer[:FRAME_BYTES])
                participant.pcm_buffer = participant.pcm_buffer[FRAME_BYTES:]

                should_start_session = participant.asr_session_state in (
                    AsrSessionState.IDLE,
                    AsrSessionState.CLOSED,
                )

            # 沉默超时，关闭 ASR 会话
            if participant.voice_detected_in_current_chunk:
                now_ms = int(time.time() * 1000)
                silence_ms = now_ms - participant.last_voice_at_ms
                if silence_ms > settings.silence_close_threshold_ms and participant.asr_session_state == AsrSessionState.STREAMING:
                    participant.asr_session_state = AsrSessionState.DRAINING
                    participant.voice_detected_in_current_chunk = False
                    should_close_session = True

        if should_start_session:
            await self._ensure_asr_session(identity)

        if frame_to_send is not None:
            client = self._asr_clients.get(identity)
            if client is not None and client.is_running:
                await client.send_audio(frame_to_send)

        if should_close_session:
            logger.info("沉默超时，开始关闭 ASR 会话: participant=%s, silence_ms=%d", identity, silence_ms)
            await self._drain_and_close_session(identity)

    async def flush_all(self):
        """排空所有参与者的音频并关闭 ASR 会话"""
        async with self._lock:
            identities = list(self.participants.keys())
        for identity in identities:
            await self._drain_and_close_session(identity)
        for identity, task in list(self._asr_tasks.items()):
            if not task.done():
                task.cancel()
                await asyncio.gather(task, return_exceptions=True)
            self._asr_tasks.pop(identity, None)
        logger.info("所有参与者 ASR 会话已清空")
