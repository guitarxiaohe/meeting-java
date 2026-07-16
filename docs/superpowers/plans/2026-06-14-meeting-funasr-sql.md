# Meeting Fun-ASR SQL Migration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extend the meeting schema so Fun-ASR transcript metadata, async close-state tracking, and single-sharer meeting state can be stored cleanly without breaking current meeting persistence.

**Architecture:** Keep `cms_meeting_session`, `cms_meeting_participant`, `cms_meeting_transcript`, and `cms_meeting_summary` as the core tables. Add meeting-close status fields and current-share fields on the session table, add ASR observability fields on the transcript table, and add indexes needed for realtime merge queries.

**Tech Stack:** MySQL, MyBatis XML, Spring Boot multi-module schema migrations

---

## File Map

- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/domain/CmsMeetingSession.java`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/domain/CmsMeetingTranscript.java`

## Task 1: Normalize Meeting Status Storage

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`

- [ ] Ensure `cms_meeting_session.status` supports `ACTIVE`, `CLOSING`, `CLOSED_SUCCESS`, and `CLOSE_FAILED`.
- [ ] Define any needed migration/update statements for existing rows using older end-state semantics.
- [ ] Verify all related mapper result maps and SQL filters align with the new status values.

## Task 2: Add Async Close Tracking Fields On `cms_meeting_session`

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/domain/CmsMeetingSession.java`

- [ ] Add `closing_started_at`.
- [ ] Add `closed_at`.
- [ ] Add `close_requested_by`.
- [ ] Add `close_result`.
- [ ] Add `close_trace_id`.
- [ ] Ensure inserts, updates, and result maps cover the new fields.

## Task 3: Add Current Share State Fields On `cms_meeting_session`

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/domain/CmsMeetingSession.java`

- [ ] Add `current_share_user_id`.
- [ ] Add `current_share_identity`.
- [ ] Add `current_share_started_at`.
- [ ] Ensure these fields are readable in meeting detail queries so frontend recovery can restore current share state.

## Task 4: Add Fun-ASR Observability Fields On `cms_meeting_transcript`

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/domain/CmsMeetingTranscript.java`

- [ ] Add `asr_provider`.
- [ ] Add `merged_segment_count`.
- [ ] Add `asr_session_id`.
- [ ] Wire the new fields through domain objects and mapper SQL.

## Task 5: Add Merge-Friendly And Recovery-Friendly Indexes

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`

- [ ] Add an index supporting “latest transcript by meeting + participant + source type” lookup.
- [ ] Add an index supporting “meeting transcript timeline” retrieval.
- [ ] Verify new indexes match the merge-query access path used by Java.

## Task 6: Decide Whether To Create `cms_meeting_screen_event` Now Or Leave It Deferred

**Files:**
- Modify: `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/sql/cms_meeting.sql`

- [ ] Keep `cms_meeting_screen_event` out of this migration if the team agrees to fully defer image-understanding work.
- [ ] If the team wants schema pre-allocation now, add the table with an explicit comment that it is unused in the current phase.
- [ ] Avoid introducing a second “current share source of truth”; current live share state should still live on `cms_meeting_session`.

## Task 7: Verify

**Files:**
- No code changes required

- [ ] Validate the SQL against a local or test database.
- [ ] Confirm mapper XML column lists, inserts, updates, and result maps stay aligned after the new fields are added.
- [ ] Verify no query still assumes `ENDED` as the only closed state.
