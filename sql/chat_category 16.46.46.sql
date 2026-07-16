-- AI 分类维护表：用于替代 chat_category 字典，并辅助 AI 判断用户问题归属分类。
CREATE TABLE IF NOT EXISTS `chat_category` (
  `category_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类 ID',
  `category_code` VARCHAR(64) NOT NULL COMMENT '分类编码',
  `category_name` VARCHAR(100) NOT NULL COMMENT '分类名称',
  `description` VARCHAR(500) DEFAULT NULL COMMENT '分类描述',
  `keywords` VARCHAR(500) DEFAULT NULL COMMENT '匹配关键词，多个用逗号分隔',
  `sort` INT DEFAULT 0 COMMENT '排序',
  `status` TINYINT DEFAULT 1 COMMENT '状态：0-禁用，1-启用',
  `create_by` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
  `update_by` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
  `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`category_id`),
  UNIQUE KEY `uk_chat_category_code` (`category_code`),
  KEY `idx_chat_category_status_sort` (`status`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 分类维护表';

INSERT INTO `chat_category` (`category_code`, `category_name`, `description`, `keywords`, `sort`, `status`, `create_by`, `create_time`)
SELECT 'GENERAL', '通用问题', '通用系统规则、兜底问答和无法归入具体业务的咨询。', '通用,默认,系统,帮助,客服', 0, 1, 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM `chat_category` WHERE `category_code` = 'GENERAL');

INSERT INTO `chat_category` (`category_code`, `category_name`, `description`, `keywords`, `sort`, `status`, `create_by`, `create_time`)
SELECT 'PROMPT', '提示词', '提示词维护、提示词分类、AI 回答规则和提示词配置相关问题。', '提示词,prompt,分类,规则,AI配置,客服配置', 10, 1, 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM `chat_category` WHERE `category_code` = 'PROMPT');

INSERT INTO `chat_category` (`category_code`, `category_name`, `description`, `keywords`, `sort`, `status`, `create_by`, `create_time`, `remark`)
SELECT UPPER(dict_value), dict_label, remark, concat_ws(',', dict_label, dict_value, remark), dict_sort,
       CASE WHEN status = '0' THEN 1 ELSE 0 END, 'admin', NOW(), '由 chat_category 字典迁移'
FROM `sys_dict_data`
WHERE dict_type = 'chat_category'
  AND dict_value IS NOT NULL
  AND dict_value != ''
  AND NOT EXISTS (
      SELECT 1 FROM `chat_category` WHERE `category_code` = UPPER(`sys_dict_data`.`dict_value`)
  );

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, is_visible, created_time, updated_time)
VALUES
    ('chatCategory', 'AI 分类', 'chat_category', 'AI 分类维护', 41, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000),
    ('chatRule', 'AI 规则', 'chat_rule', 'AI 客服规则维护', 42, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000),
    ('chatPrompt', '提示词维护', 'chat_prompt', 'AI 提示词维护', 43, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000),
    ('chatKnowledge', '知识库', 'chat_knowledge', 'AI 知识库维护', 44, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);

INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'AI 启用状态', 'chat_enable_status', '0', 'admin', NOW(), 'AI 客服维护表通用状态：1启用，0禁用'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_enable_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '启用', '1', 'chat_enable_status', 'success', 'Y', '0', 'admin', NOW(), '启用'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_enable_status' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, '禁用', '0', 'chat_enable_status', 'danger', 'N', '0', 'admin', NOW(), '禁用'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_enable_status' AND dict_value = '0');

INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'AI 规则匹配方式', 'chat_rule_match_type', '0', 'admin', NOW(), 'chat_rule.match_type 枚举'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_rule_match_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '关键词', 'KEYWORD', 'chat_rule_match_type', 'primary', 'Y', '0', 'admin', NOW(), '关键词匹配'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_match_type' AND dict_value = 'KEYWORD');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, '正则', 'REGEX', 'chat_rule_match_type', 'warning', 'N', '0', 'admin', NOW(), '正则匹配'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_match_type' AND dict_value = 'REGEX');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 3, '意图', 'INTENT', 'chat_rule_match_type', 'info', 'N', '0', 'admin', NOW(), '意图匹配'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_match_type' AND dict_value = 'INTENT');

INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'AI 规则动作类型', 'chat_rule_action_type', '0', 'admin', NOW(), 'chat_rule.action_type 枚举'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'chat_rule_action_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 1, '固定回答', 'ANSWER', 'chat_rule_action_type', 'primary', 'Y', '0', 'admin', NOW(), '直接返回 answer_template'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'ANSWER');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 2, '商品查询', 'PRODUCT_SEARCH', 'chat_rule_action_type', 'success', 'N', '0', 'admin', NOW(), '查询商品列表'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'PRODUCT_SEARCH');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 3, '价格查询', 'PRICE_QUERY', 'chat_rule_action_type', 'success', 'N', '0', 'admin', NOW(), '查询商品价格'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'PRICE_QUERY');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 4, '询问跳转', 'ASK_REDIRECT', 'chat_rule_action_type', 'warning', 'N', '0', 'admin', NOW(), '先询问用户是否跳转'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'ASK_REDIRECT');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 5, '直接跳转', 'REDIRECT', 'chat_rule_action_type', 'warning', 'N', '0', 'admin', NOW(), '直接返回 redirectUrl'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'REDIRECT');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 6, '转人工', 'HANDOFF', 'chat_rule_action_type', 'danger', 'N', '0', 'admin', NOW(), '返回人工客服话术'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'HANDOFF');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 7, '推荐查询', 'RECOMMEND', 'chat_rule_action_type', 'success', 'N', '0', 'admin', NOW(), '查询热门推荐内容'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'RECOMMEND');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 8, 'FAQ帮助', 'FAQ_HELP', 'chat_rule_action_type', 'info', 'N', '0', 'admin', NOW(), '查询售后帮助和 FAQ 内容'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'FAQ_HELP');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark)
SELECT 9, '自由对话', 'CHAT', 'chat_rule_action_type', 'info', 'N', '0', 'admin', NOW(), 'AI 兜底自由对话'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'chat_rule_action_type' AND dict_value = 'CHAT');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_RECOMMEND_DEFAULT', '推荐内容查询', 'GENERAL', 'KEYWORD',
       '推荐,热门推荐,热门产品,热销,热卖,爆款,猜你喜欢,popular,recommend,recommendation',
       20, 'RECOMMEND', '{}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_RECOMMEND_DEFAULT');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_FAQ_HELP_DEFAULT', '售后帮助查询', 'GENERAL', 'KEYWORD',
       '售后,退款,退货,退换,取消订单,保修,质保,运费,物流,发票,优惠券,账号,支付,shipping,refund,return,warranty,invoice,coupon,account,cancel order',
       21, 'FAQ_HELP', '{}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_FAQ_HELP_DEFAULT');

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatCategory', 'category_id',   '分类ID',   'number', NULL, NULL, NULL, NULL, NULL, 1,  100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'category_code', '分类编码', 'input',  NULL, NULL, NULL, NULL, NULL, 2,  140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'category_name', '分类名称', 'input',  NULL, NULL, NULL, NULL, NULL, 3,  160, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'description',   '分类描述', 'textarea', NULL, NULL, NULL, NULL, NULL, 4,  260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'keywords',      '匹配关键词', 'textarea', NULL, NULL, NULL, NULL, NULL, 5, 260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'sort',          '排序',     'number', NULL, NULL, NULL, NULL, NULL, 6,  90,  0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'status',        '状态',     'dict', NULL, 'chat_enable_status', NULL, NULL, NULL, 7,  90,  0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'remark',        '备注',     'textarea', NULL, NULL, NULL, NULL, NULL, 8, 220, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'create_by',     '创建人',   'input',  'createUser', NULL, NULL, NULL, NULL, 9, 140, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'create_time',   '创建时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 10, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'update_by',     '修改人',   'input',  'updateUser', NULL, NULL, NULL, NULL, 11, 140, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatCategory', 'update_time',   '修改时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 12, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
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

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatRule', 'rule_id',         '规则ID',     'number', NULL, NULL, NULL, NULL, NULL, 1, 100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'rule_code',       '规则编码',   'input', NULL, NULL, NULL, NULL, NULL, 2, 160, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'rule_name',       '规则名称',   'input', NULL, NULL, NULL, NULL, NULL, 3, 180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'category',        '分类',       'select', NULL, NULL, 'chatCategory', 'category_code', 'category_name', 4, 150, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'match_type',      '匹配方式',   'dict', NULL, 'chat_rule_match_type', NULL, NULL, NULL, 5, 130, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'match_pattern',   '匹配内容',   'textarea', NULL, NULL, NULL, NULL, NULL, 6, 300, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'priority',        '优先级',     'number', NULL, NULL, NULL, NULL, NULL, 7, 100, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'action_type',     '动作类型',   'dict', NULL, 'chat_rule_action_type', NULL, NULL, NULL, 8, 150, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'action_config',   '动作配置JSON', 'textarea', NULL, NULL, NULL, NULL, NULL, 9, 320, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'answer_template', '回答模板',   'textarea', NULL, NULL, NULL, NULL, NULL, 10, 420, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'status',          '状态',       'dict', NULL, 'chat_enable_status', NULL, NULL, NULL, 11, 90, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'created_at',      '创建时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 12, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatRule', 'updated_at',      '更新时间',   'datetime', NULL, NULL, NULL, NULL, NULL, 13, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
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

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES
    ('chatPrompt', 'promp_id',    '提示词ID', 'number', NULL, NULL, NULL, NULL, NULL, 1,  100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'name',        '名称',     'input',  NULL, NULL, NULL, NULL, NULL, 2,  180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'description', '描述',     'textarea', NULL, NULL, NULL, NULL, NULL, 3, 260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'content',     '提示词内容', 'textarea', NULL, NULL, NULL, NULL, NULL, 4, 420, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'category',    '分类',     'select', NULL, NULL, 'chatCategory', 'category_code', 'category_name', 5, 150, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'tags',        '标签',     'textarea', NULL, NULL, NULL, NULL, NULL, 6, 240, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'status',      '状态',     'dict', NULL, 'chat_enable_status', NULL, NULL, NULL, 7, 90, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'created_by',  '创建人',   'input', 'createUser', NULL, NULL, NULL, NULL, 8, 140, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'created_at',  '创建时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 9, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatPrompt', 'updated_at',  '更新时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 10, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'knowledge_id', '知识ID', 'number', NULL, NULL, NULL, NULL, NULL, 1, 100, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'title',        '标题',   'input', NULL, NULL, NULL, NULL, NULL, 2, 180, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'question',     '问题',   'textarea', NULL, NULL, NULL, NULL, NULL, 3, 260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'answer',       '答案',   'textarea', NULL, NULL, NULL, NULL, NULL, 4, 420, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'category',     '分类',   'select', NULL, NULL, 'chatCategory', 'category_code', 'category_name', 5, 150, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'scene',        '场景',   'input', NULL, NULL, NULL, NULL, NULL, 6, 160, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'keywords',     '关键词', 'textarea', NULL, NULL, NULL, NULL, NULL, 7, 260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'module_key',   '模块标识', 'input', NULL, NULL, NULL, NULL, NULL, 8, 130, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'entity_key',   '实体标识', 'input', NULL, NULL, NULL, NULL, NULL, 9, 140, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'sort',         '排序',   'number', NULL, NULL, NULL, NULL, NULL, 10, 90, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'status',       '状态',   'dict', NULL, 'chat_enable_status', NULL, NULL, NULL, 11, 90, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'created_by',   '创建人', 'input', 'createUser', NULL, NULL, NULL, NULL, 12, 140, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'created_at',   '创建时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 13, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL),
    ('chatKnowledge', 'updated_at',   '更新时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 14, 160, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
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

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'chatCategory',
    select_value_field = 'category_code',
    select_label_field = 'category_name',
    dict_code = NULL,
    is_fuzzy_search = 1,
    is_visible = 1,
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key IN ('chatPrompt', 'chatKnowledge')
  AND field_key = 'category';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'chat_enable_status',
    select_entity_key = NULL,
    select_value_field = NULL,
    select_label_field = NULL,
    is_visible = 1,
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key IN ('chatCategory', 'chatRule', 'chatPrompt', 'chatKnowledge')
  AND field_key = 'status';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'chat_rule_match_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'chatRule'
  AND field_key = 'match_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'chat_rule_action_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'chatRule'
  AND field_key = 'action_type';
