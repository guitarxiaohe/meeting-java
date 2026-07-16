ALTER TABLE `cms_meeting_transcript`
  ADD COLUMN `asr_provider` VARCHAR(32) DEFAULT NULL COMMENT 'ASR服务商 fun-asr/mimo' AFTER `sequence_no`,
  ADD COLUMN `merged_segment_count` INT DEFAULT 1 COMMENT '合并的语音片段数' AFTER `asr_provider`,
  ADD COLUMN `asr_session_id` VARCHAR(128) DEFAULT NULL COMMENT 'ASR会话ID' AFTER `merged_segment_count`;

ALTER TABLE `cms_meeting_transcript`
  ADD INDEX `idx_meeting_transcript_latest` (`meeting_id`, `participant_id`, `source_type`, `audio_ended_at`),
  ADD INDEX `idx_meeting_transcript_timeline` (`meeting_id`, `audio_started_at`, `id`);
