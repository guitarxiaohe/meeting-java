-- ============================================================
-- 会议系统动态实体元数据导入
-- 涉及表：cms_meeting_session, cms_meeting_participant,
--          cms_meeting_transcript, cms_meeting_summary
-- ============================================================

-- ===================== 1) 注册字典类型 =====================

-- 会议状态字典
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_time, update_time)
VALUES ('会议状态', 'cms_meeting_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_name = VALUES(dict_name), update_time = sysdate();

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_time, update_time)
VALUES
    (1, '进行中', 'ACTIVE', 'cms_meeting_status', '0', sysdate(), sysdate()),
    (2, '已结束', 'ENDED', 'cms_meeting_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_label = VALUES(dict_label), update_time = sysdate();

-- RTC状态字典
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_time, update_time)
VALUES ('RTC状态', 'cms_rtc_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_name = VALUES(dict_name), update_time = sysdate();

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_time, update_time)
VALUES
    (1, '初始化', 'INIT', 'cms_rtc_status', '0', sysdate(), sysdate()),
    (2, '运行中', 'RUNNING', 'cms_rtc_status', '0', sysdate(), sysdate()),
    (3, '已停止', 'STOPPED', 'cms_rtc_status', '0', sysdate(), sysdate()),
    (4, '失败', 'FAILED', 'cms_rtc_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_label = VALUES(dict_label), update_time = sysdate();

-- 邀请状态字典
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_time, update_time)
VALUES ('邀请状态', 'cms_invite_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_name = VALUES(dict_name), update_time = sysdate();

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_time, update_time)
VALUES
    (1, '待接受', 'PENDING', 'cms_invite_status', '0', sysdate(), sysdate()),
    (2, '已接受', 'ACCEPTED', 'cms_invite_status', '0', sysdate(), sysdate()),
    (3, '已拒绝', 'DECLINED', 'cms_invite_status', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_label = VALUES(dict_label), update_time = sysdate();

-- 总结类型字典
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_time, update_time)
VALUES ('总结类型', 'cms_summary_type', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_name = VALUES(dict_name), update_time = sysdate();

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_time, update_time)
VALUES
    (1, '阶段总结', 'STAGE', 'cms_summary_type', '0', sysdate(), sysdate()),
    (2, '最终总结', 'FINAL', 'cms_summary_type', '0', sysdate(), sysdate())
ON DUPLICATE KEY UPDATE dict_label = VALUES(dict_label), update_time = sysdate();

-- ===================== 2) 注册实体 =====================

-- meetingSession
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
SELECT 'meetingSession', '会议管理', 'cms_meeting_session', '会议主表', 22, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'cms_meeting_session')
ON DUPLICATE KEY UPDATE entity_name = VALUES(entity_name), table_name = VALUES(table_name), description = VALUES(description), sort = VALUES(sort), updated_time = VALUES(updated_time);

-- meetingParticipant
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
SELECT 'meetingParticipant', '参会人员', 'cms_meeting_participant', '会议参会人表', 23, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'cms_meeting_participant')
ON DUPLICATE KEY UPDATE entity_name = VALUES(entity_name), table_name = VALUES(table_name), description = VALUES(description), sort = VALUES(sort), updated_time = VALUES(updated_time);

-- meetingTranscript
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
SELECT 'meetingTranscript', '会议转写', 'cms_meeting_transcript', '会议转写明细表', 24, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'cms_meeting_transcript')
ON DUPLICATE KEY UPDATE entity_name = VALUES(entity_name), table_name = VALUES(table_name), description = VALUES(description), sort = VALUES(sort), updated_time = VALUES(updated_time);

-- meetingSummary
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
SELECT 'meetingSummary', '会议总结', 'cms_meeting_summary', '会议总结表', 25, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'cms_meeting_summary')
ON DUPLICATE KEY UPDATE entity_name = VALUES(entity_name), table_name = VALUES(table_name), description = VALUES(description), sort = VALUES(sort), updated_time = VALUES(updated_time);

-- ===================== 3) 清理旧字段遗留 =====================

DELETE FROM field_config WHERE entity_key = 'meetingSession'
  AND field_key NOT IN ('id','title','status','host_user_id','host_user_name','host_nick_name','started_at','ended_at','last_stage_summary_at','final_summary','last_error','rtc_room_name','rtc_status','rtc_started_at','rtc_stopped_at','rtc_worker_identity','rtc_last_heartbeat_at','audio_chunk_seconds','create_by','create_time','update_by','update_time','remark');

DELETE FROM field_config WHERE entity_key = 'meetingParticipant'
  AND field_key NOT IN ('id','meeting_id','user_id','user_name','nick_name','is_host','invite_status','invite_sent_at','accepted_at','left_at','create_by','create_time','update_by','update_time');

DELETE FROM field_config WHERE entity_key = 'meetingTranscript'
  AND field_key NOT IN ('id','meeting_id','participant_id','user_id','display_name','transcript_text','audio_started_at','audio_ended_at','participant_identity','rtc_track_id','chunk_started_at','chunk_ended_at','source_type','sequence_no','create_by','create_time');

DELETE FROM field_config WHERE entity_key = 'meetingSummary'
  AND field_key NOT IN ('id','meeting_id','summary_type','summary_index','summary_text','source_transcript_count','create_by','create_time');

-- ===================== 4) meetingSession 字段配置 =====================

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('meetingSession', 'id',                 'ID',           'number',   NULL,        NULL,               NULL, NULL, NULL, 1,  80,  0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'left'),
    ('meetingSession', 'title',              '会议标题',     'input',    NULL,        NULL,               NULL, NULL, NULL, 2,  240, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'status',             '会议状态',     'dict',     NULL,        'cms_meeting_status',NULL, NULL, NULL, 3,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'host_user_name',     '主持人账号',   'input',    NULL,        NULL,               NULL, NULL, NULL, 4,  120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'host_nick_name',     '主持人昵称',   'input',    NULL,        NULL,               NULL, NULL, NULL, 5,  120, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'started_at',         '开始时间',     'datetime', NULL,        NULL,               NULL, NULL, NULL, 6,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'ended_at',           '结束时间',     'datetime', NULL,        NULL,               NULL, NULL, NULL, 7,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'final_summary',      '最终纪要',     'textarea', NULL,        NULL,               NULL, NULL, NULL, 8,  300, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'last_error',         '最近错误',     'textarea', NULL,        NULL,               NULL, NULL, NULL, 9,  200, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_room_name',      'RTC房间',      'input',    NULL,        NULL,               NULL, NULL, NULL, 10, 150, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_status',         'RTC状态',      'dict',     NULL,        'cms_rtc_status',   NULL, NULL, NULL, 11, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_started_at',     'RTC开始时间',  'datetime', NULL,        NULL,               NULL, NULL, NULL, 12, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_stopped_at',     'RTC结束时间',  'datetime', NULL,        NULL,               NULL, NULL, NULL, 13, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_worker_identity','Worker标识',   'input',    NULL,        NULL,               NULL, NULL, NULL, 14, 150, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'rtc_last_heartbeat_at','最后心跳',   'datetime', NULL,        NULL,               NULL, NULL, NULL, 15, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'audio_chunk_seconds','音频切片秒数', 'number',   NULL,        NULL,               NULL, NULL, NULL, 16, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'last_stage_summary_at','最近阶段总结时间','datetime',NULL,     NULL,               NULL, NULL, NULL, 17, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'host_user_id',       '主持人ID',     'number',   NULL,        NULL,               NULL, NULL, NULL, 18, 100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'create_by',          '创建人',       'by',       'createUser',NULL,               NULL, NULL, NULL, 19, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'create_time',        '创建时间',     'datetime', NULL,        NULL,               NULL, NULL, NULL, 20, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'update_by',          '修改人',       'by',       'updateUser',NULL,               NULL, NULL, NULL, 21, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'update_time',        '修改时间',     'datetime', NULL,        NULL,               NULL, NULL, NULL, 22, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSession', 'remark',             '备注',         'textarea', NULL,        NULL,               NULL, NULL, NULL, 23, 200, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name), field_type = VALUES(field_type), field_role = VALUES(field_role),
    dict_code = VALUES(dict_code), select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field), select_label_field = VALUES(select_label_field),
    sort = VALUES(sort), width = VALUES(width), is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible), updated_time = VALUES(updated_time), fixed = VALUES(fixed);

-- ===================== 5) meetingParticipant 字段配置 =====================

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('meetingParticipant', 'id',            'ID',         'number',   NULL,        NULL,               NULL, NULL, NULL, 1,  80,  0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'left'),
    ('meetingParticipant', 'meeting_id',    '会议ID',     'number',   NULL,        NULL,               NULL, NULL, NULL, 2,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'user_id',       '用户ID',     'number',   NULL,        NULL,               NULL, NULL, NULL, 3,  100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'user_name',     '用户账号',   'input',    NULL,        NULL,               NULL, NULL, NULL, 4,  120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'nick_name',     '用户昵称',   'input',    NULL,        NULL,               NULL, NULL, NULL, 5,  120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'is_host',       '是否主持人', 'switch',   NULL,        NULL,               NULL, NULL, NULL, 6,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'invite_status', '邀请状态',   'dict',     NULL,        'cms_invite_status',NULL, NULL, NULL, 7,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'invite_sent_at','邀请发送时间','datetime', NULL,        NULL,               NULL, NULL, NULL, 8,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'accepted_at',   '接受时间',   'datetime', NULL,        NULL,               NULL, NULL, NULL, 9,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'left_at',       '离开时间',   'datetime', NULL,        NULL,               NULL, NULL, NULL, 10, 180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'create_by',     '创建人',     'by',       'createUser',NULL,               NULL, NULL, NULL, 11, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'create_time',   '创建时间',   'datetime', NULL,        NULL,               NULL, NULL, NULL, 12, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'update_by',     '修改人',     'by',       'updateUser',NULL,               NULL, NULL, NULL, 13, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingParticipant', 'update_time',   '修改时间',   'datetime', NULL,        NULL,               NULL, NULL, NULL, 14, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name), field_type = VALUES(field_type), field_role = VALUES(field_role),
    dict_code = VALUES(dict_code), select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field), select_label_field = VALUES(select_label_field),
    sort = VALUES(sort), width = VALUES(width), is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible), updated_time = VALUES(updated_time), fixed = VALUES(fixed);

-- ===================== 6) meetingTranscript 字段配置 =====================

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('meetingTranscript', 'id',                  'ID',           'number',   NULL, NULL, NULL, NULL, NULL, 1,  80,  0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'left'),
    ('meetingTranscript', 'meeting_id',          '会议ID',       'number',   NULL, NULL, NULL, NULL, NULL, 2,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'participant_id',      '参会人ID',     'number',   NULL, NULL, NULL, NULL, NULL, 3,  100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'user_id',             '发言人ID',     'number',   NULL, NULL, NULL, NULL, NULL, 4,  100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'display_name',        '发言人',       'input',    NULL, NULL, NULL, NULL, NULL, 5,  120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'transcript_text',     '转写内容',     'textarea', NULL, NULL, NULL, NULL, NULL, 6,  400, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'audio_started_at',    '音频开始时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 7,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'audio_ended_at',      '音频结束时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 8,  180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'participant_identity', 'RTC参与者',   'input',    NULL, NULL, NULL, NULL, NULL, 9,  150, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'rtc_track_id',        'RTC轨道ID',   'input',    NULL, NULL, NULL, NULL, NULL, 10, 150, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'chunk_started_at',    '切片开始时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 11, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'chunk_ended_at',      '切片结束时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 12, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'source_type',         '来源类型',     'input',    NULL, NULL, NULL, NULL, NULL, 13, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'sequence_no',         '序列号',       'number',   NULL, NULL, NULL, NULL, NULL, 14, 80,  0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'create_by',           '创建人',       'by',       'createUser', NULL, NULL, NULL, NULL, 15, 120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingTranscript', 'create_time',         '创建时间',     'datetime', NULL, NULL, NULL, NULL, NULL, 16, 180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name), field_type = VALUES(field_type), field_role = VALUES(field_role),
    dict_code = VALUES(dict_code), select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field), select_label_field = VALUES(select_label_field),
    sort = VALUES(sort), width = VALUES(width), is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible), updated_time = VALUES(updated_time), fixed = VALUES(fixed);

-- ===================== 7) meetingSummary 字段配置 =====================

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('meetingSummary', 'id',                     'ID',         'number',   NULL, NULL, NULL, NULL, NULL, 1,  80,  0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, 'left'),
    ('meetingSummary', 'meeting_id',             '会议ID',     'number',   NULL, NULL, NULL, NULL, NULL, 2,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'summary_type',           '总结类型',   'dict',     NULL, 'cms_summary_type', NULL, NULL, NULL, 3,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'summary_index',          '阶段序号',   'number',   NULL, NULL, NULL, NULL, NULL, 4,  80,  0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'summary_text',           '总结内容',   'textarea', NULL, NULL, NULL, NULL, NULL, 5,  400, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'source_transcript_count','转写条数',   'number',   NULL, NULL, NULL, NULL, NULL, 6,  100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'create_by',              '创建人',     'by',       'createUser', NULL, NULL, NULL, NULL, 7,  120, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('meetingSummary', 'create_time',            '创建时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 8,  180, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name), field_type = VALUES(field_type), field_role = VALUES(field_role),
    dict_code = VALUES(dict_code), select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field), select_label_field = VALUES(select_label_field),
    sort = VALUES(sort), width = VALUES(width), is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible), updated_time = VALUES(updated_time), fixed = VALUES(fixed);

-- ===================== 8) 主子表关系 =====================

INSERT INTO entity_relation_config (parent_entity_key, child_entity_key, parent_field_key, child_field_key, sheet_name, sort, is_enabled, created_time, updated_time)
VALUES
    ('meetingSession', 'meetingParticipant', 'id', 'meeting_id', '参会人员', 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
    ('meetingSession', 'meetingTranscript',  'id', 'meeting_id', '会议转写', 2, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
    ('meetingSession', 'meetingSummary',     'id', 'meeting_id', '会议总结', 3, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000)
ON DUPLICATE KEY UPDATE
    sheet_name = VALUES(sheet_name), sort = VALUES(sort), is_enabled = VALUES(is_enabled), updated_time = VALUES(updated_time);
