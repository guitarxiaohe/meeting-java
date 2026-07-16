# Meeting Assistant Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a meeting assistant in `sprintboot` that uses existing login state and `/ws/notify` for invites, stores meetings in MySQL, and restores the meeting view after refresh.

**Architecture:** Add CMS meeting persistence and invitation APIs in `xiaohe-cms`, extend `WsMessage` and WebSocket dispatch for meeting events, and add a dedicated Vue route plus Pinia store in `xiaoheDOM`.

**Tech Stack:** Spring Boot 2.7, MyBatis XML, Vue 3, Vite, TypeScript, Pinia, Element Plus

---

## File Map

- Create: `sql/cms_meeting.sql`
- Create: `xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/**`
- Create: `xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `xiaohe-common/src/main/java/com/xiaohe/common/core/domain/WsMessage.java`
- Create: `xiaoheDOM/src/api/modules/meeting.ts`
- Create: `xiaoheDOM/src/api/modules/meeting.type.ts`
- Create: `xiaoheDOM/src/stores/modules/meeting.ts`
- Create: `xiaoheDOM/src/views/meeting-assistant/index.vue`
- Modify: `xiaoheDOM/src/router/index.ts`
- Modify: `xiaoheDOM/src/stores/index.ts`
- Modify: `xiaoheDOM/src/types/ws.ts`
- Modify: `xiaoheDOM/src/composables/use-websocket.ts`
- Modify: `xiaoheDOM/src/layout/index.vue`

### Task 1: Add backend persistence for meetings

- [ ] Create SQL for session, participant, transcript, summary tables
- [ ] Add meeting domain classes and mapper interfaces
- [ ] Add MyBatis XML queries and basic CRUD service
- [ ] Verify Maven module compiles

### Task 2: Add invitation and meeting APIs

- [ ] Implement create/current/pending/accept/detail/stop/audio/resend endpoints
- [ ] Reuse `NotifyPushService` to send invite notifications
- [ ] Extend `WsMessage` with meeting payload support
- [ ] Verify backend compiles

### Task 3: Add AI summary and DingTalk integration in Java

- [ ] Implement Xiaomi ASR gateway
- [ ] Implement summary gateway
- [ ] Implement DingTalk sender
- [ ] Trigger stage summary on upload interval checks and final summary on stop

### Task 4: Add Vue meeting route and store

- [ ] Add meeting API types and request functions
- [ ] Add meeting Pinia store with persistence
- [ ] Add `/meeting-assistant` route and page
- [ ] Add invite selection, pending invite entry, and active meeting rendering

### Task 5: Extend existing WebSocket consumption

- [ ] Route `meeting_*` websocket messages into the meeting store
- [ ] Keep invite notifications using current popup behavior
- [ ] Initialize pending invites after login layout mount
- [ ] Verify frontend type-check/build

### Task 6: Verify refresh recovery

- [ ] Confirm `currentMeetingId` persistence and current-meeting restore flow
- [ ] Confirm active page reload triggers detail reload and capture resume attempt
- [ ] Run backend compile and frontend build/type-check
