-- 对话日志表：记录每次用户提问和 AI/规则回答
CREATE TABLE IF NOT EXISTS chat_conversation_log (
    log_id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '日志ID',
    session_id      VARCHAR(128)  DEFAULT NULL COMMENT '会话ID',
    question        VARCHAR(2000) NOT NULL COMMENT '用户提问',
    answer          TEXT          DEFAULT NULL COMMENT 'AI/规则回答',
    intent          VARCHAR(64)   DEFAULT NULL COMMENT '命中意图(action type)',
    category        VARCHAR(64)   DEFAULT NULL COMMENT '分类',
    rule_id         BIGINT        DEFAULT NULL COMMENT '命中规则ID，null表示AI fallback',
    source          VARCHAR(32)   NOT NULL COMMENT '来源：RULE / AI_FALLBACK',
    response_time_ms INT          DEFAULT NULL COMMENT '响应耗时(ms)',
    ip              VARCHAR(64)   DEFAULT NULL COMMENT '用户IP',
    locale          VARCHAR(32)   DEFAULT NULL COMMENT '语言',
    created_at      DATETIME      NOT NULL COMMENT '创建时间',
    INDEX idx_session_id (session_id),
    INDEX idx_created_at (created_at),
    INDEX idx_source (source)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI客服对话日志';

-- 来源字典
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '对话来源', 'chat_conversation_source', '0', 'admin', NOW(), '对话日志来源枚举'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_conversation_source');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '规则命中', 'RULE', 'chat_conversation_source', 'success', 'Y', '0', 'admin', NOW(), '规则命中'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_conversation_source' AND dict_value = 'RULE');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, 'AI 兜底', 'AI_FALLBACK', 'chat_conversation_source', 'info', 'N', '0', 'admin', NOW(), 'AI 兜底回答'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_conversation_source' AND dict_value = 'AI_FALLBACK');

-- 实体配置
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
VALUES ('chatConversationLog', '对话日志', 'chat_conversation_log', 'AI客服对话日志', 46, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);

-- 字段配置
INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatConversationLog', 'log_id',           '日志ID',     'number',   NULL, NULL, NULL, NULL, NULL, 1, 100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'session_id',       '会话ID',     'input',    NULL, NULL, NULL, NULL, NULL, 2, 180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'question',         '提问内容',   'textarea', NULL, NULL, NULL, NULL, NULL, 3, 320, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'answer',           '回答内容',   'textarea', NULL, NULL, NULL, NULL, NULL, 4, 400, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'intent',           '命中意图',   'dict',     NULL, 'chat_rule_action_type', NULL, NULL, NULL, 5, 140, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'category',         '分类',       'input',    NULL, NULL, NULL, NULL, NULL, 6, 120, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'rule_id',          '规则ID',     'number',   NULL, NULL, NULL, NULL, NULL, 7, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'source',           '来源',       'dict',     NULL, 'chat_conversation_source', NULL, NULL, NULL, 8, 110, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'response_time_ms', '耗时(ms)',   'number',   NULL, NULL, NULL, NULL, NULL, 9, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'ip',               '用户IP',     'input',    NULL, NULL, NULL, NULL, NULL, 10, 140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'locale',           '语言',       'input',    NULL, NULL, NULL, NULL, NULL, 11, 90, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatConversationLog', 'created_at',       '创建时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 12, 160, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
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
