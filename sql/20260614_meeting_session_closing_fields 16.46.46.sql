ALTER TABLE `cms_meeting_session`
  MODIFY COLUMN `status` VARCHAR(32) NOT NULL COMMENT '会议状态 ACTIVE/CLOSING/CLOSED_SUCCESS/CLOSE_FAILED',
  ADD COLUMN IF NOT EXISTS `closing_started_at` DATETIME DEFAULT NULL COMMENT '关闭流程开始时间' AFTER `audio_chunk_seconds`,
  ADD COLUMN IF NOT EXISTS `closed_at` DATETIME DEFAULT NULL COMMENT '会议关闭完成时间' AFTER `closing_started_at`,
  ADD COLUMN IF NOT EXISTS `close_requested_by` VARCHAR(64) DEFAULT NULL COMMENT '关闭请求人' AFTER `closed_at`,
  ADD COLUMN IF NOT EXISTS `close_result` VARCHAR(32) DEFAULT NULL COMMENT '关闭结果 CLOSED_SUCCESS/CLOSE_FAILED' AFTER `close_requested_by`,
  ADD COLUMN IF NOT EXISTS `close_trace_id` VARCHAR(64) DEFAULT NULL COMMENT '关闭链路追踪ID' AFTER `close_result`,
  ADD COLUMN IF NOT EXISTS `current_share_user_id` BIGINT DEFAULT NULL COMMENT '当前共享屏幕用户ID' AFTER `close_trace_id`,
  ADD COLUMN IF NOT EXISTS `current_share_identity` VARCHAR(128) DEFAULT NULL COMMENT '当前共享屏幕参与者标识' AFTER `current_share_user_id`,
  ADD COLUMN IF NOT EXISTS `current_share_started_at` DATETIME DEFAULT NULL COMMENT '当前屏幕共享开始时间' AFTER `current_share_identity`;
