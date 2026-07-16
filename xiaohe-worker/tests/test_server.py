import os
import sys
import unittest
from unittest.mock import AsyncMock
from types import SimpleNamespace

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

from app.models import MeetingStopRequest
from app.server import active_meetings, active_runners, stop_meeting


class StopMeetingTest(unittest.IsolatedAsyncioTestCase):
    async def test_stop_meeting_should_ignore_runner_removed_during_stop(self):
        meeting_id = 39
        active_meetings.clear()
        active_runners.clear()
        active_meetings[meeting_id] = object()

        runner = type("Runner", (), {})()
        runner.processor = type("Processor", (), {"flush_all": AsyncMock()})()

        async def stop_and_remove_runner():
            active_runners.pop(meeting_id, None)

        runner.stop = AsyncMock(side_effect=stop_and_remove_runner)
        active_runners[meeting_id] = runner

        response = await stop_meeting(
            MeetingStopRequest(meetingId=meeting_id), token="worker-token"
        )

        runner.stop.assert_awaited_once()
        runner.processor.flush_all.assert_awaited_once()
        self.assertEqual(response["status"], "stopped")
        self.assertNotIn(meeting_id, active_runners)
        self.assertNotIn(meeting_id, active_meetings)


if __name__ == "__main__":
    unittest.main()
