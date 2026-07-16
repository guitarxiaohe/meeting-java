# Meeting Fun-ASR Worker Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the current MiMo chunk-based ASR path in `xiaohe-worker` with true streaming Fun-ASR while preserving existing Java transcript callback contracts and meeting lifecycle integration.

**Architecture:** Keep LiveKit audio ingestion in Python, open one Fun-ASR realtime session per participant, stream small PCM frames continuously, normalize Aliyun events into `partial` and `final`, and keep Java transcript ingestion unchanged except for improved timing and sequence guarantees.

**Tech Stack:** Python, FastAPI, LiveKit Python SDK, Aliyun DashScope / Fun-ASR realtime API

---

## File Map

- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/livekit_runner.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/models.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/config.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/chunk_uploader.py`

## Task 1: Remove MiMo ASR As The Primary Transcript Path

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/config.py`

- [ ] Replace the current MiMo `chat/completions` audio upload implementation with a Fun-ASR realtime client.
- [ ] Add worker config for `DASHSCOPE_API_KEY`, `FUN_ASR_MODEL`, `FUN_ASR_FRAME_MS`, `FUN_ASR_SAMPLE_RATE`, and related timeouts.
- [ ] Stop treating 1s/2s/3s business chunks as ASR request payloads.

## Task 2: Establish One Streaming ASR Session Per Participant

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/models.py`

- [ ] Model a participant-level ASR session lifecycle: `IDLE -> STARTING -> STREAMING -> DRAINING -> CLOSED`.
- [ ] Ensure each participant gets an isolated realtime session.
- [ ] Preserve participant identity, display name, and user ID across the session lifecycle.
- [ ] Prevent one participant’s ASR failure from blocking the rest of the room.

## Task 3: Stream PCM Frames In Realtime

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/livekit_runner.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`

- [ ] Keep LiveKit audio subscription as the source of truth for incoming audio.
- [ ] Buffer incoming PCM only long enough to emit the Fun-ASR frame size, targeting roughly `100ms` sends.
- [ ] Avoid large business chunks before sending audio to Aliyun.
- [ ] Ensure the worker continues to honor the project’s `16k / mono / PCM / 16-bit` assumptions.

## Task 4: Normalize Fun-ASR Events Into Stable `partial/final` Transcript Updates

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/chunk_uploader.py`

- [ ] Map Aliyun incremental events to `partial`.
- [ ] Map Aliyun sentence-confirmed events to `final`.
- [ ] Keep a stable `sequenceNo` per utterance so Java can merge correctly.
- [ ] Avoid re-sending identical partial text payloads.
- [ ] Populate `audioStartedAtMs` and `audioEndedAtMs` deterministically from Aliyun timestamps or worker frame timing.

## Task 5: Handle VAD, Silence Close, And Tail Final Recovery

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/config.py`

- [ ] Keep VAD only for deciding when to open, drain, and close realtime sessions, not for chunked ASR uploads.
- [ ] Add a silence-close threshold so the worker can stop sending and wait for final sentence completion.
- [ ] On participant leave or meeting stop, drain pending frames and wait for tail `final` when possible.
- [ ] Clean up session state even when no final can be recovered.

## Task 6: Integrate Worker Shutdown With The New Async Meeting Close Flow

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/server.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/livekit_runner.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`

- [ ] Make sure worker stop still completes cleanly when Java has already moved the meeting into `CLOSING`.
- [ ] Flush or drain live participant ASR sessions before disconnecting from LiveKit.
- [ ] Preserve compatibility with Java’s `worker-started`, `worker-stopped`, and `worker-heartbeat` callbacks.

## Task 7: Add Realtime Metrics And Debug Logging

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`

- [ ] Log session start, first frame send, first partial receive, first final receive, and close time per participant.
- [ ] Include enough identifiers to correlate worker logs with Java `close_trace_id` or meeting/session traces later.
- [ ] Keep logs high-signal and safe for production use.

## Task 8: Verify

**Files:**
- No code changes required

- [ ] Run a focused Python syntax validation such as `python3 -m py_compile` on touched worker modules.
- [ ] Verify that worker transcript callbacks still hit the existing Java `/rtc/transcript` contract.
- [ ] Test multi-speaker overlap and confirm one participant’s stream does not block another.
