-- 规则匹配明细表：记录每次提问下候选规则的得分与最终执行情况
CREATE TABLE IF NOT EXISTS chat_rule_match_log (
    match_log_id       BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '明细ID',
    conversation_log_id BIGINT       DEFAULT NULL COMMENT '对话日志ID',
    session_id         VARCHAR(128)  DEFAULT NULL COMMENT '会话ID',
    question           VARCHAR(2000) NOT NULL COMMENT '用户提问',
    match_phase        VARCHAR(32)   NOT NULL COMMENT '匹配阶段：DIRECT / AI_PLAN',
    rule_id            BIGINT        DEFAULT NULL COMMENT '规则ID',
    rule_code          VARCHAR(128)  DEFAULT NULL COMMENT '规则编码',
    rule_name          VARCHAR(255)  DEFAULT NULL COMMENT '规则名称',
    priority           BIGINT        DEFAULT NULL COMMENT '规则优先级',
    match_type         VARCHAR(32)   DEFAULT NULL COMMENT '匹配方式',
    action_type        VARCHAR(64)   DEFAULT NULL COMMENT '动作类型',
    category           VARCHAR(64)   DEFAULT NULL COMMENT '规则分类',
    score              INT           NOT NULL COMMENT '匹配得分',
    threshold_score    INT           NOT NULL COMMENT '执行阈值',
    matched            TINYINT       NOT NULL DEFAULT 0 COMMENT '是否有匹配分',
    selected           TINYINT       NOT NULL DEFAULT 0 COMMENT '是否本阶段最高分',
    executed           TINYINT       NOT NULL DEFAULT 0 COMMENT '是否最终执行',
    created_at         DATETIME      NOT NULL COMMENT '创建时间',
    INDEX idx_conversation_log_id (conversation_log_id),
    INDEX idx_session_id (session_id),
    INDEX idx_rule_id (rule_id),
    INDEX idx_created_at (created_at),
    INDEX idx_selected_executed (selected, executed)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI客服规则匹配明细';

INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '规则匹配阶段', 'chat_rule_match_phase', '0', 'admin', NOW(), '规则匹配明细阶段枚举'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_rule_match_phase');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '直接匹配', 'DIRECT', 'chat_rule_match_phase', 'primary', 'Y', '0', 'admin', NOW(), '不经过 AI 意图计划的首次规则匹配'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_match_phase' AND dict_value = 'DIRECT');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, 'AI计划后匹配', 'AI_PLAN', 'chat_rule_match_phase', 'warning', 'N', '0', 'admin', NOW(), 'AI 意图计划后的第二次规则匹配'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_match_phase' AND dict_value = 'AI_PLAN');

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
VALUES ('chatRuleMatchLog', '规则匹配明细', 'chat_rule_match_log', 'AI客服规则候选得分明细', 47, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatRuleMatchLog', 'match_log_id',        '明细ID',       'number',   NULL, NULL, NULL, NULL, NULL, 1, 110, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'conversation_log_id', '对话日志ID',   'number',   NULL, NULL, NULL, NULL, NULL, 2, 120, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'session_id',          '会话ID',       'input',    NULL, NULL, NULL, NULL, NULL, 3, 180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'question',            '提问内容',     'textarea', NULL, NULL, NULL, NULL, NULL, 4, 320, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'match_phase',         '匹配阶段',     'dict',     NULL, 'chat_rule_match_phase', NULL, NULL, NULL, 5, 130, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'rule_id',             '规则ID',       'number',   NULL, NULL, NULL, NULL, NULL, 6, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'rule_code',           '规则编码',     'input',    NULL, NULL, NULL, NULL, NULL, 7, 180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'rule_name',           '规则名称',     'input',    NULL, NULL, NULL, NULL, NULL, 8, 200, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'priority',            '优先级',       'number',   NULL, NULL, NULL, NULL, NULL, 9, 90, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'match_type',          '匹配方式',     'dict',     NULL, 'chat_rule_match_type', NULL, NULL, NULL, 10, 110, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'action_type',         '动作类型',     'dict',     NULL, 'chat_rule_action_type', NULL, NULL, NULL, 11, 130, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'category',            '规则分类',     'input',    NULL, NULL, NULL, NULL, NULL, 12, 120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'score',               '匹配得分',     'number',   NULL, NULL, NULL, NULL, NULL, 13, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'threshold_score',     '执行阈值',     'number',   NULL, NULL, NULL, NULL, NULL, 14, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'matched',             '是否匹配',     'switch',   NULL, NULL, NULL, NULL, NULL, 15, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'selected',            '阶段最高分',   'switch',   NULL, NULL, NULL, NULL, NULL, 16, 110, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'executed',            '最终执行',     'switch',   NULL, NULL, NULL, NULL, NULL, 17, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRuleMatchLog', 'created_at',          '创建时间',     'datetime', NULL, NULL, NULL, NULL, NULL, 18, 160, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name),
    field_type = VALUES(field_type),
    field_role = VALUES(field_role),
    dict_code = VALUES(dict_code),
    select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field),
    select_label_field = VALUES(select_label_field),
    sort = VALUES(sort),
    width = VALUES(width),
    is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);
