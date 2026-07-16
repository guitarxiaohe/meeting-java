# Meeting Fun-ASR Java Backend Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Update the Java meeting backend to support Fun-ASR-driven transcript input, database-driven meeting recovery rules, async MQ-based meeting close, and single-sharer screen-share control without changing the overall frontend contract shape.

**Architecture:** Keep Java as the meeting business orchestrator. Continue accepting worker transcript callbacks, merge confirmed utterances into durable transcript rows, broadcast explicit meeting and screen-share state events, and treat meeting close as a database state transition plus MQ-driven asynchronous shutdown workflow.

**Tech Stack:** Spring Boot 2.7, MyBatis XML, WebSocket push, MQ integration, LiveKit control callbacks

---

## File Map

- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingRtcController.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingController.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/ICmsMeetingService.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-admin/src/main/resources/application.yml`

## Task 1: Introduce The New Meeting Status Model

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`

- [ ] Replace or normalize any remaining `ENDED`-style assumptions into `ACTIVE`, `CLOSING`, `CLOSED_SUCCESS`, and `CLOSE_FAILED`.
- [ ] Ensure “current meeting” and “resume meeting” queries only treat `ACTIVE` as resumable.
- [ ] Prevent meeting recovery paths once a meeting enters `CLOSING`.

## Task 2: Make “Stop Meeting” A Fast State Transition Plus MQ Dispatch

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingController.java`

- [ ] Change the stop-meeting synchronous path so it only validates, writes `CLOSING`, records close metadata, and dispatches MQ work.
- [ ] Ensure the HTTP response returns immediately after dispatch.
- [ ] Reject repeated stop requests for non-`ACTIVE` meetings without spawning duplicate close jobs.

## Task 3: Implement MQ-Based Async Close Orchestration

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-admin/src/main/resources/application.yml`

- [ ] Define MQ payload requirements for meeting close, including trace correlation.
- [ ] On async success, write `CLOSED_SUCCESS`, close timestamps, and final close result.
- [ ] On async failure, write `CLOSE_FAILED` and persist `last_error`.
- [ ] Add timeout or fallback handling so meetings do not remain indefinitely in `CLOSING`.

## Task 4: Keep Transcript Callback Contract Stable While Supporting Fun-ASR Semantics

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`

- [ ] Keep `/rtc/transcript` request shape unchanged.
- [ ] Continue treating `partial` as transient WebSocket-only state.
- [ ] Treat `final` as durable transcript input.
- [ ] Add guardrails against duplicate `final` updates from realtime ASR.

## Task 5: Merge Confirmed Same-Speaker Speech Into Durable Segments

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`

- [ ] Implement “same meeting + same participant + close-enough timing” transcript merge rules.
- [ ] Prevent exact duplicate text from being appended twice.
- [ ] Update audio/chunk end times and merge counters when extending an existing transcript row.
- [ ] Leave interaction-source transcripts on their current persistence path.

## Task 6: Update Summary Triggers To Consume Durable Confirmed Inputs Only

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`

- [ ] Ensure realtime summary generation consumes confirmed merged speech plus meeting interactions only.
- [ ] Keep stage-summary throttling intact.
- [ ] Generate final summary near the end of the async close flow, after tail transcripts are collected.

## Task 7: Add Explicit Meeting State And Share State WebSocket Events

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`

- [ ] Broadcast `meeting_state_changed` whenever meeting status changes.
- [ ] Broadcast `meeting_screen_share_state` whenever sharing starts or stops.
- [ ] Ensure resume-entry UI can disappear in realtime when status changes to `CLOSING`.

## Task 8: Implement Single-Sharer Screen-Share Control

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`

- [ ] Add start-share and stop-share business logic with `ACTIVE`-meeting checks.
- [ ] Store the current sharer on `cms_meeting_session` as the single source of truth.
- [ ] Add meeting-level concurrency protection so only one concurrent share-start can succeed.
- [ ] Return a clear business error when another participant is already sharing.

## Task 9: Preserve Worker Auth And Close-Trace Observability

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingRtcController.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`

- [ ] Keep worker internal-token validation intact.
- [ ] Add logging for close-trace IDs, async close results, and transcript merge decisions.
- [ ] Make failure modes diagnosable without exposing sensitive payloads.

## Task 10: Verify

**Files:**
- No code changes required

- [ ] Run `./mvnw -pl xiaohe-cms -am -DskipTests compile`
- [ ] Run focused meeting-module tests if present.
- [ ] Manually verify stop-meeting returns quickly while final state transitions occur asynchronously.
