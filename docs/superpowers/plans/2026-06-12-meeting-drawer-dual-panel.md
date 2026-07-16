# Meeting Drawer Dual Panel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep the raw per-speaker transcript feed in the upper panel while adding a lower live AI summary panel that updates from Xiaomi-powered RTC summary events.

**Architecture:** Split the current merged frontend feed into two computed outputs: transcript-only blocks and a single live summary view model. On the backend RTC path, keep transcript persistence unchanged, restore persisted stage-summary generation, and add a transient WebSocket live-summary event so the lower panel can refresh like a continuously polished note.

**Tech Stack:** Vue 3, Pinia, Vitest, Spring Boot, WebSocket push, Xiaomi Mimo chat completions

---

### Task 1: Lock Store Expectations

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.vitest.test.ts`

- [ ] Add a failing store test for separate raw transcript blocks and live summary text/state.
- [ ] Run `pnpm test:run src/stores/modules/meeting.vitest.test.ts` and confirm the new expectation fails for the right reason.

### Task 2: Implement Frontend Store Split

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/api/modules/meeting.type.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`

- [ ] Add the live-summary payload/type needed for WebSocket consumption.
- [ ] Replace the merged narrative feed with separate transcript feed and summary view-model outputs.
- [ ] Add live-summary WebSocket consumption without changing transcript persistence behavior.

### Task 3: Implement Dual-Panel Drawer UI

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/locales/zh-CN.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/locales/zh-TW.ts`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/locales/en-US.ts`

- [ ] Keep the current upper raw-transcript region.
- [ ] Add a lower AI live-summary card with “整理中/已整理完成” states and subtle generating motion.
- [ ] Update locale keys used by the new split layout.

### Task 4: Restore RTC Summary Generation

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`

- [ ] Add a failing expectation if there is an existing test harness; otherwise validate via focused code-path checks after implementation.
- [ ] Implement Xiaomi-backed RTC stage summary generation instead of the current stub.
- [ ] Push a transient live-summary WebSocket event so the lower panel can refresh between persisted summaries.

### Task 5: Verify

**Files:**
- No code changes required

- [ ] Run `pnpm test:run src/stores/modules/meeting.vitest.test.ts`
- [ ] Run `pnpm type-check`
- [ ] Run a focused backend compile/test command if feasible for the touched Java module.
