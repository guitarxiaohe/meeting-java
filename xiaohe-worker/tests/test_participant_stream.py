import os
import sys
import unittest
from unittest.mock import AsyncMock, patch
from types import SimpleNamespace

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))

if "websockets" not in sys.modules:
    sys.modules["websockets"] = SimpleNamespace(
        WebSocketClientProtocol=object,
        exceptions=SimpleNamespace(ConnectionClosed=Exception),
    )

from app.models import MeetingState
from app.participant_stream import ParticipantStreamProcessor, normalize_pcm16le_bytes


class ParticipantStreamProcessorTest(unittest.IsolatedAsyncioTestCase):
    def test_normalize_pcm16le_bytes_should_keep_int16_memoryview_layout(self):
        pcm = b"\x01\x00\x02\x00\xfd\xff"
        memory = memoryview(bytearray(pcm)).cast("h")

        normalized = normalize_pcm16le_bytes(memory)

        self.assertEqual(normalized, pcm)

    async def test_participant_state_buffers_should_not_be_shared(self):
        meeting_state = MeetingState(
            meeting_id=11,
            room_name="meeting-11",
            livekit_url="ws://127.0.0.1:7880",
            worker_token="token",
        )
        processor = ParticipantStreamProcessor(meeting_state)

        first = processor.participants.get("user-1")
        self.assertIsNone(first)

        await processor.add_participant("user-1", "track-1", "甲", 1)
        await processor.add_participant("user-2", "track-2", "乙", 2)

        processor.participants["user-1"].pcm_buffer.extend(b"\x01\x02")
        self.assertEqual(bytes(processor.participants["user-1"].pcm_buffer), b"\x01\x02")
        self.assertEqual(bytes(processor.participants["user-2"].pcm_buffer), b"")

    async def test_drain_and_close_session_should_wait_for_receiver_task(self):
        meeting_state = MeetingState(
            meeting_id=10,
            room_name="meeting-10",
            livekit_url="ws://127.0.0.1:7880",
            worker_token="token",
        )
        processor = ParticipantStreamProcessor(meeting_state)
        await processor.add_participant("user-2", "track-1", "成员", 2)

        call_order = []

        async def stop_client():
            call_order.append("stop")

        async def close_client():
            call_order.append("close")

        async def recv_loop_tail():
            await __import__("asyncio").sleep(0.6)
            call_order.append("recv_done")

        client = type("Client", (), {})()
        client.stop = AsyncMock(side_effect=stop_client)
        client.close = AsyncMock(side_effect=close_client)
        processor._asr_clients["user-2"] = client
        processor._asr_tasks["user-2"] = __import__("asyncio").create_task(recv_loop_tail())

        await processor._drain_and_close_session("user-2")

        self.assertEqual(["stop", "recv_done", "close"], call_order)
        self.assertTrue(processor._asr_tasks["user-2"].done())

    async def test_ensure_asr_session_should_not_start_duplicate_sessions(self):
        meeting_state = MeetingState(
            meeting_id=12,
            room_name="meeting-12",
            livekit_url="ws://127.0.0.1:7880",
            worker_token="token",
        )
        processor = ParticipantStreamProcessor(meeting_state)
        await processor.add_participant("user-3", "track-3", "丙", 3)

        started_sessions = []

        class FakeClient:
            def __init__(self, session_id):
                self._session_id = session_id
                self.is_running = False

            async def connect(self):
                await __import__("asyncio").sleep(0.05)
                self.is_running = True
                started_sessions.append(self._session_id)
                return True

            async def recv_event(self):
                await __import__("asyncio").sleep(0.01)
                return None

            async def close(self):
                self.is_running = False

            async def stop(self):
                self.is_running = False

        with patch("app.participant_stream.FunAsrRealtimeClient", FakeClient):
            await __import__("asyncio").gather(
                processor._ensure_asr_session("user-3"),
                processor._ensure_asr_session("user-3"),
            )

        self.assertEqual(len(started_sessions), 1)
        self.assertEqual(
            processor.participants["user-3"].asr_session_state.value, "STREAMING"
        )
        self.assertIsNotNone(processor._asr_clients.get("user-3"))


if __name__ == "__main__":
    unittest.main()
