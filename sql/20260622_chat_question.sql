CREATE TABLE IF NOT EXISTS `chat_question` (
  `question_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '问题 ID',
  `session_id` VARCHAR(64) DEFAULT NULL COMMENT '会话 ID',
  `question` TEXT NOT NULL COMMENT '用户问题',
  `category` VARCHAR(64) DEFAULT NULL COMMENT '分类编码',
  `scene` VARCHAR(64) DEFAULT NULL COMMENT '场景',
  `module_key` VARCHAR(64) DEFAULT NULL COMMENT '模块标识',
  `entity_key` VARCHAR(64) DEFAULT NULL COMMENT '实体标识',
  `page_path` VARCHAR(255) DEFAULT NULL COMMENT '页面路径',
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '处理状态：PENDING/RULE_CREATED/IGNORED',
  `resolved_rule_id` BIGINT DEFAULT NULL COMMENT '关联规则 ID',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`question_id`),
  KEY `idx_chat_question_status_created` (`status`, `created_at`),
  KEY `idx_chat_question_resolved_rule` (`resolved_rule_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 规则未命中问题记录表';

INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'AI 问题处理状态', 'chat_question_status', '0', 'admin', NOW(), 'chat_question.status 枚举'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_question_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '待处理', 'PENDING', 'chat_question_status', 'warning', 'Y', '0', 'admin', NOW(), '未创建规则'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_question_status' AND dict_value = 'PENDING');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, '已建规则', 'RULE_CREATED', 'chat_question_status', 'success', 'N', '0', 'admin', NOW(), '已根据问题创建规则'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_question_status' AND dict_value = 'RULE_CREATED');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 3, '已忽略', 'IGNORED', 'chat_question_status', 'info', 'N', '0', 'admin', NOW(), '无需生成规则'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_question_status' AND dict_value = 'IGNORED');

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
VALUES ('chatQuestion', 'AI 问题记录', 'chat_question', 'AI 规则未命中问题记录', 45, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatQuestion', 'question_id',       '问题ID',     'number',   NULL, NULL, NULL, NULL, NULL, 1, 100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'session_id',        '会话ID',     'input',    NULL, NULL, NULL, NULL, NULL, 2, 180, 1, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'question',          '问题内容',   'textarea', NULL, NULL, NULL, NULL, NULL, 3, 360, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'category',          '分类',       'select',   NULL, NULL, 'chatCategory', 'category_code', 'category_name', 4, 150, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'scene',             '场景',       'input',    NULL, NULL, NULL, NULL, NULL, 5, 140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'module_key',        '模块标识',   'input',    NULL, NULL, NULL, NULL, NULL, 6, 140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'entity_key',        '实体标识',   'input',    NULL, NULL, NULL, NULL, NULL, 7, 140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'page_path',         '页面路径',   'input',    NULL, NULL, NULL, NULL, NULL, 8, 220, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'status',            '处理状态',   'dict',     NULL, 'chat_question_status', NULL, NULL, NULL, 9, 120, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'resolved_rule_id',  '关联规则',   'select',   NULL, NULL, 'chatRule', 'rule_id', 'rule_name', 10, 180, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'created_at',        '创建时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 11, 160, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatQuestion', 'updated_at',        '更新时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 12, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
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
