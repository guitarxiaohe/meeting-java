# Meeting Fun-ASR Frontend Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Update the meeting frontend so transcript recovery, drawer recovery, share-screen controls, and resume-entry visibility all follow the new database-driven meeting state model while consuming Fun-ASR-driven transcript events without changing the user-facing meeting flow.

**Architecture:** Keep the browser connected to LiveKit and the existing meeting store/WebSocket pipeline, but tighten the restore rules so the UI can only re-enter meetings when backend session status is `ACTIVE`. Add share-screen state consumption, disable competing share actions in real time, and ensure transcript rendering continues to merge same-speaker partial/final updates into one readable feed.

**Tech Stack:** Vue 3, Vite, TypeScript, Pinia, Element Plus, LiveKit browser SDK

---

## File Map

- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/meeting-participant-grid/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.vitest.test.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/api/modules/meeting.type.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/api/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/types/ws.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/composables/use-livekit-room.ts`

## Task 1: Lock Meeting Recovery Rules To Backend Session Status

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.vitest.test.ts`

- [ ] Add or update store expectations so `canResumeMeetingDrawer` and any auto-resume logic only return true when backend `session.status === 'ACTIVE'`.
- [ ] Ensure `CLOSING`, `CLOSED_SUCCESS`, and `CLOSE_FAILED` all close recovery paths, including the blue “重新打开抽屉” floating entry.
- [ ] Verify refresh recovery uses backend meeting detail as source of truth instead of local cached owner or drawer state.

## Task 2: Consume New Meeting State WebSocket Events

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/types/ws.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/api/modules/meeting.type.ts`

- [ ] Add WebSocket payload typing for `meeting_state_changed`.
- [ ] Update the meeting store so `ACTIVE`, `CLOSING`, `CLOSED_SUCCESS`, and `CLOSE_FAILED` immediately affect resume-entry visibility, drawer visibility, and meeting availability.
- [ ] Ensure state-change handling is idempotent across refreshes and duplicate events.

## Task 3: Preserve Same-Speaker Transcript Rendering While Switching To Fun-ASR Event Rhythm

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.vitest.test.ts`

- [ ] Keep `meeting_transcript_partial` as transient UI state only, without making it part of persisted transcript history.
- [ ] Continue merging same-speaker continuous speech into one visual line/segment in the transcript panel.
- [ ] Ensure `final` replaces or extends the same-speaker partial draft instead of creating duplicate rows in the UI.
- [ ] Confirm auto-scroll still works after the transcript feed becomes more frequent under Fun-ASR.

## Task 4: Add Share-Screen State Consumption And Button Disable Rules

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/meeting-participant-grid/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/api/modules/meeting.type.ts`

- [ ] Add state typing and store consumption for `meeting_screen_share_state`.
- [ ] Disable the share-screen button for all non-sharers while another user is sharing.
- [ ] Switch the sharer’s action to “停止共享”.
- [ ] Keep the button disabled whenever meeting status is not `ACTIVE`.

## Task 5: Implement Share-Screen Main-Stage UI Behavior

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/meeting-participant-grid/index.vue`

- [ ] Promote the current shared screen to the main visual region when sharing starts.
- [ ] Add a clear toggle between large stage view and minimized floating view for the shared content.
- [ ] Keep participant cards visible as a supporting region while screen sharing is active.
- [ ] Ensure the main area falls back cleanly when sharing stops.

## Task 6: Respect Multi-Window Rules During Meeting Close And Screen Share

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/composables/use-livekit-room.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`

- [ ] Ensure all windows lose resume eligibility as soon as meeting status becomes `CLOSING`.
- [ ] Keep transcript visibility allowed in passive windows while preserving RTC-owner-only publishing behavior.
- [ ] Prepare share-screen initiation logic so only the intended active window can start screen sharing later without conflicting state.

## Task 7: Verify

**Files:**
- No code changes required

- [ ] Run `pnpm test:run src/stores/modules/meeting.vitest.test.ts`
- [ ] Run `pnpm type-check`
- [ ] Manually verify the floating “重新打开抽屉” entry appears only for `ACTIVE` meetings and disappears immediately on `CLOSING`.
- [ ] Manually verify one-user-only screen-share button behavior using mocked or real share-state events.
