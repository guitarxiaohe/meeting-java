import os
import sys
import unittest
from types import SimpleNamespace
from unittest.mock import AsyncMock

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))

if "websockets" not in sys.modules:
    sys.modules["websockets"] = SimpleNamespace(
        WebSocketClientProtocol=object,
        exceptions=SimpleNamespace(ConnectionClosed=Exception),
    )

if "livekit" not in sys.modules:
    sys.modules["livekit"] = SimpleNamespace(
        rtc=SimpleNamespace(
            Room=object,
            RoomOptions=lambda **kwargs: kwargs,
            RemoteParticipant=object,
            RemoteTrackPublication=object,
            Track=object,
            RemoteAudioTrack=object,
            AudioStream=object,
        )
    )

from app.livekit_runner import LiveKitRunner
from app.models import MeetingState


class LiveKitRunnerTest(unittest.IsolatedAsyncioTestCase):
    async def test_subscribe_audio_track_should_skip_duplicate_publication(self):
        meeting_state = MeetingState(
            meeting_id=13,
            room_name="meeting-13",
            livekit_url="ws://127.0.0.1:7880",
            worker_token="token",
        )
        runner = LiveKitRunner(meeting_state)
        runner._running = True
        runner.processor.add_participant = AsyncMock()
        runner.processor.process_audio = AsyncMock()
        runner.processor._ensure_asr_session = AsyncMock()

        audio_stream_created = []

        class FakeAudioTrack:
            pass

        class FakeAudioStream:
            def __init__(self, track, sample_rate, num_channels, frame_size_ms):
                audio_stream_created.append((track, sample_rate, num_channels, frame_size_ms))
                self._yielded = False

            def __aiter__(self):
                return self

            async def __anext__(self):
                if not self._yielded:
                    self._yielded = True
                    await __import__("asyncio").sleep(0.05)
                raise StopAsyncIteration

        participant = SimpleNamespace(identity="user-3", name="成员")
        publication = SimpleNamespace(sid="TR_TEST_DUP", track=FakeAudioTrack())

        original_audio_track = sys.modules["livekit"].rtc.RemoteAudioTrack
        original_audio_stream = sys.modules["livekit"].rtc.AudioStream
        sys.modules["livekit"].rtc.RemoteAudioTrack = FakeAudioTrack
        sys.modules["livekit"].rtc.AudioStream = FakeAudioStream
        try:
            await __import__("asyncio").gather(
                runner._subscribe_audio_track(participant, publication),
                runner._subscribe_audio_track(participant, publication),
            )
        finally:
            sys.modules["livekit"].rtc.RemoteAudioTrack = original_audio_track
            sys.modules["livekit"].rtc.AudioStream = original_audio_stream

        self.assertEqual(len(audio_stream_created), 1)
        runner.processor.add_participant.assert_awaited_once()
        runner.processor._ensure_asr_session.assert_awaited_once_with("user-3")


if __name__ == "__main__":
    unittest.main()
