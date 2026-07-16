ALTER TABLE `cms_meeting_session`
  ADD COLUMN IF NOT EXISTS `link` VARCHAR(500) DEFAULT NULL COMMENT '邀请链接' AFTER `public_code`;
