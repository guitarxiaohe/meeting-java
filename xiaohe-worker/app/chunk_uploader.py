import httpx
import io
import wave
import logging
from typing import Optional
from .config import settings
from .models import ParticipantState

logger = logging.getLogger(__name__)


def create_wav_bytes(pcm_data: bytes, sample_rate: int = 16000, sample_width: int = 2, channels: int = 1) -> bytes:
    """
    将 PCM 数据转换为 WAV 格式

    Args:
        pcm_data: PCM 音频数据
        sample_rate: 采样率
        sample_width: 采样位宽（字节）
        channels: 声道数

    Returns:
        WAV 格式的字节数据
    """
    buffer = io.BytesIO()
    with wave.open(buffer, 'wb') as wav_file:
        wav_file.setnchannels(channels)
        wav_file.setsampwidth(sample_width)
        wav_file.setframerate(sample_rate)
        wav_file.writeframes(pcm_data)
    return buffer.getvalue()


async def upload_chunk(
    meeting_id: int,
    participant: ParticipantState,
    sample_rate: int = 16000,
    sample_width: int = 2,
    channels: int = 1,
) -> bool:
    """
    上传音频片段到 Java 后端

    Args:
        meeting_id: 会议 ID
        participant: 参与者状态
        sample_rate: 采样率
        sample_width: 采样位宽（字节）

    Returns:
        是否上传成功
    """
    if len(participant.pcm_buffer) == 0:
        return False

    # 转换为 WAV 格式
    wav_bytes = create_wav_bytes(bytes(participant.pcm_buffer), sample_rate, sample_width, channels)

    # 构建文件名
    filename = f"chunk_{participant.participant_identity}_{participant.sequence_no}.wav"

    # 构建上传 URL
    url = f"{settings.java_backend_url}/cms/meeting/session/{meeting_id}/rtc/chunk"

    # 构建表单数据
    files = {
        "file": (filename, wav_bytes, "audio/wav")
    }

    data = {
        "participantIdentity": participant.participant_identity,
        "speakerDisplayName": participant.speaker_display_name,
        "rtcTrackId": participant.rtc_track_id or "",
        "audioStartedAtMs": str(participant.chunk_started_at_ms),
        "audioEndedAtMs": str(participant.chunk_started_at_ms + participant.chunk_duration_ms),
        "sequenceNo": str(participant.sequence_no)
    }
    if participant.speaker_user_id is not None:
        data["speakerUserId"] = str(participant.speaker_user_id)
    headers = {
        "Authorization": f"Bearer {settings.worker_internal_token}"
    }

    try:
        async with httpx.AsyncClient() as client:
            response = await client.post(
                url,
                files=files,
                data=data,
                headers=headers,
                timeout=30.0
            )

            if response.status_code == 200:
                logger.info(f"上传音频片段成功: meeting_id={meeting_id}, participant={participant.participant_identity}, sequence_no={participant.sequence_no}")
                return True
            else:
                logger.error(f"上传音频片段失败: status_code={response.status_code}, response={response.text}")
                return False

    except Exception as e:
        logger.error(f"上传音频片段异常: {e}")
        return False


async def report_transcript(
    meeting_id: int,
    participant_identity: str,
    speaker_display_name: str,
    speaker_user_id: Optional[int],
    audio_started_at_ms: int,
    audio_ended_at_ms: int,
    sequence_no: int,
    transcript_text: str,
    status: str,
) -> bool:
    """
    上报转写结果到 Java 后端

    Args:
        meeting_id: 会议 ID
        participant_identity: 参与者身份标识
        speaker_display_name: 发言人显示名
        speaker_user_id: 用户 ID（可选）
        audio_started_at_ms: 音频起始时间戳（毫秒）
        audio_ended_at_ms: 音频结束时间戳（毫秒）
        sequence_no: 序列号
        transcript_text: 转写文本
        status: 状态 'partial' 或 'final'

    Returns:
        是否上报成功
    """
    url = f"{settings.java_backend_url}/cms/meeting/session/{meeting_id}/rtc/transcript"

    data = {
        "participantIdentity": participant_identity,
        "speakerDisplayName": speaker_display_name,
        "audioStartedAtMs": str(audio_started_at_ms),
        "audioEndedAtMs": str(audio_ended_at_ms),
        "sequenceNo": str(sequence_no),
        "transcriptText": transcript_text,
        "status": status,
    }
    if speaker_user_id is not None:
        data["speakerUserId"] = str(speaker_user_id)

    headers = {
        "Authorization": f"Bearer {settings.worker_internal_token}"
    }

    try:
        async with httpx.AsyncClient() as client:
            response = await client.post(
                url,
                data=data,
                headers=headers,
                timeout=10.0,
            )

            if response.status_code == 200:
                logger.info(
                    "上报转写成功: meeting_id=%d, participant=%s, seq=%d, status=%s",
                    meeting_id, participant_identity, sequence_no, status,
                )
                return True
            else:
                logger.error(
                    "上报转写失败: status_code=%d, response=%s",
                    response.status_code, response.text,
                )
                return False

    except Exception as e:
        logger.error("上报转写异常: %s: %r", type(e).__name__, e)
        return False


async def notify_worker_status(meeting_id: int, status: str, extra_data: dict = None):
    """
    通知 Java 后端 Worker 状态

    Args:
        meeting_id: 会议 ID
        status: 状态类型 (worker-started, worker-stopped, worker-heartbeat)
        extra_data: 额外数据
    """
    url = f"{settings.java_backend_url}/cms/meeting/session/{meeting_id}/rtc/{status}"

    headers = {
        "Authorization": f"Bearer {settings.worker_internal_token}"
    }

    data = extra_data or {}

    try:
        async with httpx.AsyncClient() as client:
            response = await client.post(
                url,
                json=data,
                headers=headers,
                timeout=10.0
            )

            if response.status_code == 200:
                logger.info(f"通知 Worker 状态成功: {status}, meeting_id={meeting_id}")
            else:
                logger.error(f"通知 Worker 状态失败: status_code={response.status_code}")

    except Exception as e:
        logger.error(f"通知 Worker 状态异常: {e}")
