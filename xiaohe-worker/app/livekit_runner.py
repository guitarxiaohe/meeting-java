import asyncio
import logging
from typing import Optional
from livekit import rtc
from .config import settings
from .models import MeetingState
from .participant_stream import ParticipantStreamProcessor
from .chunk_uploader import notify_worker_status

logger = logging.getLogger(__name__)
TARGET_SAMPLE_RATE = 16000
TARGET_NUM_CHANNELS = 1


class LiveKitRunner:
    """
    LiveKit 房间运行器

    负责连接 LiveKit 房间、订阅参与者音轨、接收音频数据。
    """

    def __init__(self, meeting_state: MeetingState):
        self.meeting_state = meeting_state
        self.room: Optional[rtc.Room] = None
        self.processor = ParticipantStreamProcessor(meeting_state)
        self._running = False
        self._subscribed_track_sids = set()
        self._subscription_lock = asyncio.Lock()

    async def start(self):
        """启动 LiveKit 连接"""
        try:
            logger.info(f"正在连接 LiveKit 房间: {self.meeting_state.room_name}")

            # 创建房间连接
            self.room = rtc.Room()

            # 注册事件处理器
            self.room.on("participant_connected", self._on_participant_connected)
            self.room.on("participant_disconnected", self._on_participant_disconnected)
            self.room.on("track_published", self._on_track_published)
            self.room.on("track_subscribed", self._on_track_subscribed)
            self.room.on("track_unsubscribed", self._on_track_unsubscribed)
            self.room.on("disconnected", self._on_disconnected)

            # 连接房间
            await self.room.connect(
                self.meeting_state.livekit_url,
                self.meeting_state.worker_token,
                options=rtc.RoomOptions(
                    auto_subscribe=True,
                )
            )

            self._running = True
            logger.info(f"已连接到 LiveKit 房间: {self.meeting_state.room_name}")

            # 通知 Java 后端 Worker 已启动
            await notify_worker_status(self.meeting_state.meeting_id, "worker-started")

            # LiveKit Python SDK exposes current remote users via remote_participants.
            for participant in self.room.remote_participants.values():
                await self._handle_existing_participant(participant)

        except Exception as e:
            logger.error(f"连接 LiveKit 房间失败: {e}")
            raise

    async def stop(self):
        """停止 LiveKit 连接 — 先停止接收音频，排空 ASR，再断开"""
        self._running = False

        if self.room:
            try:
                # 先断开 LiveKit（停止接收新音频）
                await self.room.disconnect()
                logger.info("已断开 LiveKit 房间连接")
            except Exception as e:
                logger.error("断开 LiveKit 连接异常: %s", e)

        # 通知 Java 后端 Worker 已停止
        await notify_worker_status(self.meeting_state.meeting_id, "worker-stopped")

    async def _handle_existing_participant(self, participant: rtc.RemoteParticipant):
        """处理已存在的参与者"""
        for publication in list(participant.track_publications.values()):
            if publication.track and isinstance(publication.track, rtc.RemoteAudioTrack):
                await self._subscribe_audio_track(participant, publication)

    def _on_participant_connected(self, participant: rtc.RemoteParticipant):
        """参与者连接事件"""
        logger.info(f"参与者连接: {participant.identity}")
        # 自动订阅由 RoomOptions.auto_subscribe 控制

    def _on_participant_disconnected(self, participant: rtc.RemoteParticipant):
        """参与者断开事件"""
        logger.info(f"参与者断开: {participant.identity}")
        asyncio.create_task(self.processor.remove_participant(participant.identity))

    def _on_track_published(self, publication: rtc.RemoteTrackPublication, participant: rtc.RemoteParticipant):
        """轨道发布事件"""
        logger.debug(f"轨道发布: {publication.sid} from {participant.identity}")

    def _on_track_subscribed(self, track: rtc.Track, publication: rtc.RemoteTrackPublication, participant: rtc.RemoteParticipant):
        """轨道订阅事件"""
        if isinstance(track, rtc.RemoteAudioTrack):
            logger.info(f"已订阅音频轨道: participant={participant.identity}, track={publication.sid}")
            asyncio.create_task(self._subscribe_audio_track(participant, publication))

    def _on_track_unsubscribed(self, track: rtc.Track, publication: rtc.RemoteTrackPublication, participant: rtc.RemoteParticipant):
        """轨道取消订阅事件"""
        logger.debug(f"轨道取消订阅: {publication.sid} from {participant.identity}")
        self._subscribed_track_sids.discard(publication.sid)

    def _on_disconnected(self, reason: str):
        """断开连接事件"""
        logger.info(f"LiveKit 连接断开: {reason}")
        self._running = False

    async def _subscribe_audio_track(self, participant: rtc.RemoteParticipant, publication: rtc.RemoteTrackPublication):
        """订阅音频轨道"""
        track = publication.track
        if not track:
            return

        async with self._subscription_lock:
            if publication.sid in self._subscribed_track_sids:
                logger.debug("跳过重复音频订阅: participant=%s, track=%s", participant.identity, publication.sid)
                return
            self._subscribed_track_sids.add(publication.sid)

        # 从 identity 解析用户信息
        identity = participant.identity
        user_id = None
        if identity.startswith("user-"):
            try:
                user_id = int(identity[5:])
            except ValueError:
                pass

        display_name = participant.name or identity

        # 添加到处理器
        await self.processor.add_participant(
            identity=identity,
            track_id=publication.sid,
            display_name=display_name,
            user_id=user_id
        )
        prewarm_task = asyncio.create_task(self.processor._ensure_asr_session(identity))

        # 创建音频流接收器
        audio_stream = rtc.AudioStream(
            track,
            sample_rate=TARGET_SAMPLE_RATE,
            num_channels=TARGET_NUM_CHANNELS,
            frame_size_ms=settings.fun_asr_frame_ms,
        )
        logger.info(f"开始接收音频流: participant={identity}, track={publication.sid}")

        try:
            # 接收音频数据
            async for event in audio_stream:
                if not self._running:
                    break

                frame = event.frame
                await self.processor.process_audio(
                    identity,
                    frame.data,
                    sample_rate=frame.sample_rate,
                    num_channels=frame.num_channels,
                    samples_per_channel=frame.samples_per_channel,
                )
        finally:
            if not prewarm_task.done():
                prewarm_task.cancel()
                await asyncio.gather(prewarm_task, return_exceptions=True)
            self._subscribed_track_sids.discard(publication.sid)
