from pydantic import BaseModel, Field
from typing import Optional
from datetime import datetime
from enum import Enum


class AsrSessionState(str, Enum):
    IDLE = "IDLE"
    STARTING = "STARTING"
    STREAMING = "STREAMING"
    DRAINING = "DRAINING"
    CLOSED = "CLOSED"


class MeetingStartRequest(BaseModel):
    """会议启动请求"""
    meetingId: int
    roomName: str
    livekitUrl: str
    workerToken: str


class MeetingStopRequest(BaseModel):
    """会议停止请求"""
    meetingId: int


class ParticipantState(BaseModel):
    """参与者状态"""
    meeting_id: int
    participant_identity: str
    speaker_user_id: Optional[int] = None
    speaker_display_name: str
    rtc_track_id: Optional[str] = None
    pcm_buffer: bytearray = Field(default_factory=bytearray)
    sequence_no: int = 0
    chunk_started_at_ms: int = 0
    chunk_duration_ms: int = 0
    last_voice_at_ms: int = 0
    voice_detected_in_current_chunk: bool = False
    sample_rate: int = 16000
    num_channels: int = 1
    sample_width: int = 2
    audio_debug_logged: bool = False
    asr_session_state: AsrSessionState = AsrSessionState.IDLE
    asr_session_id: Optional[str] = None

    class Config:
        arbitrary_types_allowed = True


class MeetingState(BaseModel):
    """会议状态"""
    meeting_id: int
    room_name: str
    livekit_url: str
    worker_token: str
    participants: dict = Field(default_factory=dict)
    is_running: bool = True
