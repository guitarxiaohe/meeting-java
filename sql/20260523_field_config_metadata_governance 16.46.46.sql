-- 动态字段配置治理增量：模糊查询、字典编码、关联实体对齐

-- 按物理表存在情况补充缺失实体
INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'noteCategory', '笔记分类', 'sys_note_category', '笔记分类管理', 14, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_note_category'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'note', '笔记', 'sys_note', '笔记管理', 15, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_note'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'project', '项目', 'project_info', '项目管理', 16, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_info'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'projectType', '项目类型', 'project_type', '项目类型管理', 19, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_type'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'projectConfig', '项目配置', 'project_config', '项目配置管理', 20, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_config'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

INSERT INTO entity_config (entity_key, entity_name, table_name, description, sort, created_time)
SELECT 'wsMsgLog', '消息日志', 'sys_ws_msg_log', 'WebSocket消息日志', 21, UNIX_TIMESTAMP() * 1000
FROM dual
WHERE EXISTS (
    SELECT 1
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_ws_msg_log'
)
ON DUPLICATE KEY UPDATE
    entity_name = VALUES(entity_name),
    table_name = VALUES(table_name),
    description = VALUES(description),
    sort = VALUES(sort);

-- 清理当前库中没有物理表的可选实体配置
DELETE FROM field_config
WHERE entity_key IN ('noteCategory', 'note', 'project', 'projectType', 'projectConfig', 'wsMsgLog')
  AND entity_key NOT IN (
      SELECT ec.entity_key
      FROM entity_config ec
      JOIN information_schema.TABLES t
        ON t.TABLE_SCHEMA = DATABASE()
       AND t.TABLE_NAME = ec.table_name
      WHERE ec.entity_key IN ('noteCategory', 'note', 'project', 'projectType', 'projectConfig', 'wsMsgLog')
  );

DELETE FROM entity_config
WHERE entity_key IN ('noteCategory', 'note', 'project', 'projectType', 'projectConfig', 'wsMsgLog')
  AND table_name NOT IN (
      SELECT TABLE_NAME
      FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE()
  );

-- 为已纳入治理的实体补齐缺失 field_config 基础记录
INSERT IGNORE INTO field_config (
    entity_key,
    field_key,
    field_name,
    field_type,
    field_role,
    dict_code,
    select_entity_key,
    sort,
    is_fuzzy_search,
    is_visible,
    created_time,
    updated_time
)
SELECT
    ec.entity_key,
    c.COLUMN_NAME,
    IFNULL(NULLIF(c.COLUMN_COMMENT, ''), c.COLUMN_NAME),
    NULL,
    NULL,
    NULL,
    NULL,
    c.ORDINAL_POSITION,
    0,
    1,
    UNIX_TIMESTAMP() * 1000,
    UNIX_TIMESTAMP() * 1000
FROM entity_config ec
JOIN information_schema.COLUMNS c
    ON c.TABLE_SCHEMA = DATABASE()
   AND c.TABLE_NAME = ec.table_name
WHERE ec.entity_key IN (
    'user', 'dept', 'role', 'menu', 'dict', 'dictData', 'config', 'operLog', 'loginLog',
    'job', 'jobLog', 'notice', 'post', 'noteCategory', 'note', 'project', 'projectType',
    'projectConfig', 'fieldConfig', 'wsMsgLog'
);

-- 业务字典：项目类型
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '项目类型', 'project_type', '0', 'admin', NOW(), '项目类型字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'project_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, 'Vue', '1', 'project_type', 'primary', 'Y', '0', 'admin', NOW(), 'Vue 项目', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'project_type' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, 'React', '2', 'project_type', 'success', 'N', '0', 'admin', NOW(), 'React 项目', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'project_type' AND dict_value = '2');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, 'UniApp', '3', 'project_type', 'warning', 'N', '0', 'admin', NOW(), 'UniApp 项目', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'project_type' AND dict_value = '3');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 4, 'Three', '4', 'project_type', 'info', 'N', '0', 'admin', NOW(), 'Three 项目', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'project_type' AND dict_value = '4');

-- 业务字典：项目面向终端
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '项目面向终端', 'sys_client_type', '0', 'admin', NOW(), '项目面向终端字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_client_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, 'Web', '1', 'sys_client_type', 'primary', 'Y', '0', 'admin', NOW(), 'Web 端', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_client_type' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '移动端', '2', 'sys_client_type', 'success', 'N', '0', 'admin', NOW(), '移动端', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_client_type' AND dict_value = '2');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '桌面端', '3', 'sys_client_type', 'warning', 'N', '0', 'admin', NOW(), '桌面端', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_client_type' AND dict_value = '3');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 4, '其他', '4', 'sys_client_type', 'info', 'N', '0', 'admin', NOW(), '其他终端', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_client_type' AND dict_value = '4');

-- 业务字典：笔记类型
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '笔记类型', 'sys_note_type', '0', 'admin', NOW(), '笔记类型字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_note_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '目录', '1', 'sys_note_type', 'warning', 'N', '0', 'admin', NOW(), '目录', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_note_type' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '笔记', '2', 'sys_note_type', 'primary', 'Y', '0', 'admin', NOW(), '笔记', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_note_type' AND dict_value = '2');

-- 业务字典：任务并发策略
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '任务并发策略', 'sys_job_concurrent', '0', 'admin', NOW(), '定时任务并发策略'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_job_concurrent');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '允许', '0', 'sys_job_concurrent', 'primary', 'N', '0', 'admin', NOW(), '允许并发执行', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_job_concurrent' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '禁止', '1', 'sys_job_concurrent', 'danger', 'Y', '0', 'admin', NOW(), '禁止并发执行', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_job_concurrent' AND dict_value = '1');

-- 业务字典：任务计划执行错误策略
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '计划执行错误策略', 'sys_job_misfire_policy', '0', 'admin', NOW(), '定时任务计划执行错误策略'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_job_misfire_policy');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '立即执行', '1', 'sys_job_misfire_policy', 'primary', 'N', '0', 'admin', NOW(), '错过后立即执行', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_job_misfire_policy' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '执行一次', '2', 'sys_job_misfire_policy', 'warning', 'N', '0', 'admin', NOW(), '错过后执行一次', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_job_misfire_policy' AND dict_value = '2');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '放弃执行', '3', 'sys_job_misfire_policy', 'danger', 'Y', '0', 'admin', NOW(), '错过后放弃执行', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_job_misfire_policy' AND dict_value = '3');

-- 业务字典：WebSocket 消息类型
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '消息类型', 'sys_ws_msg_type', '0', 'admin', NOW(), 'WebSocket 消息类型'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_ws_msg_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '通知', 'notice', 'sys_ws_msg_type', 'primary', 'Y', '0', 'admin', NOW(), '通知消息', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_msg_type' AND dict_value = 'notice');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '系统', 'system', 'sys_ws_msg_type', 'warning', 'N', '0', 'admin', NOW(), '系统消息', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_msg_type' AND dict_value = 'system');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '告警', 'alert', 'sys_ws_msg_type', 'danger', 'N', '0', 'admin', NOW(), '告警消息', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_msg_type' AND dict_value = 'alert');

-- 业务字典：WebSocket 发送状态
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '消息发送状态', 'sys_ws_send_status', '0', 'admin', NOW(), 'WebSocket 消息发送状态'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_ws_send_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '待发送', '0', 'sys_ws_send_status', 'warning', 'Y', '0', 'admin', NOW(), '待发送', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_send_status' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '已发送', '1', 'sys_ws_send_status', 'success', 'N', '0', 'admin', NOW(), '已发送', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_send_status' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '发送失败', '2', 'sys_ws_send_status', 'danger', 'N', '0', 'admin', NOW(), '发送失败', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_ws_send_status' AND dict_value = '2');

-- 业务字典：操作类别
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '操作类别', 'sys_operator_type', '0', 'admin', NOW(), '操作日志操作类别'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_operator_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '其它', '0', 'sys_operator_type', 'info', 'Y', '0', 'admin', NOW(), '其它', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_operator_type' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '后台用户', '1', 'sys_operator_type', 'primary', 'N', '0', 'admin', NOW(), '后台用户', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_operator_type' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '手机端用户', '2', 'sys_operator_type', 'success', 'N', '0', 'admin', NOW(), '手机端用户', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_operator_type' AND dict_value = '2');

-- 业务字典：公告状态
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '公告状态', 'sys_notice_status', '0', 'admin', NOW(), '公告状态字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_notice_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '正常', '0', 'sys_notice_status', 'primary', 'Y', '0', 'admin', NOW(), '正常', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_notice_status' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '关闭', '1', 'sys_notice_status', 'danger', 'N', '0', 'admin', NOW(), '关闭', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_notice_status' AND dict_value = '1');

-- 业务字典：菜单外链
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '菜单外链', 'sys_menu_is_frame', '0', 'admin', NOW(), '菜单是否为外链'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_menu_is_frame');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '是', '0', 'sys_menu_is_frame', 'warning', 'N', '0', 'admin', NOW(), '外链', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_is_frame' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '否', '1', 'sys_menu_is_frame', 'primary', 'Y', '0', 'admin', NOW(), '非外链', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_is_frame' AND dict_value = '1');

-- 业务字典：菜单缓存
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '菜单缓存', 'sys_menu_is_cache', '0', 'admin', NOW(), '菜单缓存策略'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_menu_is_cache');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '缓存', '0', 'sys_menu_is_cache', 'success', 'Y', '0', 'admin', NOW(), '缓存', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_is_cache' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '不缓存', '1', 'sys_menu_is_cache', 'info', 'N', '0', 'admin', NOW(), '不缓存', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_is_cache' AND dict_value = '1');

-- 业务字典：菜单类型
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '菜单类型', 'sys_menu_type', '0', 'admin', NOW(), '菜单类型字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_menu_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '目录', 'M', 'sys_menu_type', 'warning', 'N', '0', 'admin', NOW(), '目录', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_type' AND dict_value = 'M');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '菜单', 'C', 'sys_menu_type', 'primary', 'Y', '0', 'admin', NOW(), '菜单', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_type' AND dict_value = 'C');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '按钮', 'F', 'sys_menu_type', 'info', 'N', '0', 'admin', NOW(), '按钮', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_menu_type' AND dict_value = 'F');

-- 业务字典：角色数据范围
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '角色数据范围', 'sys_role_data_scope', '0', 'admin', NOW(), '角色数据范围字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_role_data_scope');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '全部数据权限', '1', 'sys_role_data_scope', 'danger', 'N', '0', 'admin', NOW(), '全部数据权限', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_role_data_scope' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '自定义数据权限', '2', 'sys_role_data_scope', 'warning', 'N', '0', 'admin', NOW(), '自定义数据权限', '#e6a23c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_role_data_scope' AND dict_value = '2');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 3, '本部门数据权限', '3', 'sys_role_data_scope', 'primary', 'Y', '0', 'admin', NOW(), '本部门数据权限', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_role_data_scope' AND dict_value = '3');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 4, '本部门及以下数据权限', '4', 'sys_role_data_scope', 'success', 'N', '0', 'admin', NOW(), '本部门及以下数据权限', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_role_data_scope' AND dict_value = '4');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 5, '仅本人数据权限', '5', 'sys_role_data_scope', 'info', 'N', '0', 'admin', NOW(), '仅本人数据权限', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_role_data_scope' AND dict_value = '5');

-- 业务字典：笔记公开状态
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '笔记公开状态', 'sys_note_public', '0', 'admin', NOW(), '笔记公开状态字典'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_note_public');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '私有', '0', 'sys_note_public', 'info', 'Y', '0', 'admin', NOW(), '私有', '#909399'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_note_public' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '公开', '1', 'sys_note_public', 'success', 'N', '0', 'admin', NOW(), '公开', '#67c23a'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_note_public' AND dict_value = '1');

-- 业务字典：操作状态
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT '操作状态', 'sys_oper_status', '0', 'admin', NOW(), '操作日志状态'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_oper_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 1, '正常', '0', 'sys_oper_status', 'primary', 'Y', '0', 'admin', NOW(), '正常', '#409eff'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_oper_status' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, is_default, status, create_by, create_time, remark, tag_color)
SELECT 2, '异常', '1', 'sys_oper_status', 'danger', 'N', '0', 'admin', NOW(), '异常', '#f56c6c'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_oper_status' AND dict_value = '1');

-- 先重置已纳入治理页面的模糊查询标记
UPDATE field_config
SET is_fuzzy_search = 0,
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key IN (
    'user', 'dept', 'role', 'menu', 'dict', 'dictData', 'config', 'operLog', 'loginLog',
    'job', 'jobLog', 'notice', 'post', 'noteCategory', 'note', 'project', 'projectType',
    'projectConfig', 'fieldConfig', 'wsMsgLog'
);

-- 按各页面 Mapper XML 中的 like 查询回填模糊搜索字段
UPDATE field_config
SET is_fuzzy_search = 1,
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('config', 'config_name'),
    ('config', 'config_key'),
    ('loginLog', 'ipaddr'),
    ('loginLog', 'user_name'),
    ('dept', 'dept_name'),
    ('role', 'role_name'),
    ('role', 'role_key'),
    ('menu', 'menu_name'),
    ('menu', 'path'),
    ('dict', 'dict_name'),
    ('dict', 'dict_type'),
    ('dictData', 'dict_label'),
    ('operLog', 'title'),
    ('operLog', 'oper_name'),
    ('post', 'post_code'),
    ('post', 'post_name'),
    ('notice', 'notice_title'),
    ('notice', 'create_by'),
    ('user', 'user_name'),
    ('user', 'phonenumber'),
    ('job', 'job_name'),
    ('job', 'invoke_target'),
    ('jobLog', 'job_name'),
    ('jobLog', 'invoke_target'),
    ('noteCategory', 'category_name'),
    ('note', 'note_title'),
    ('note', 'note_tags'),
    ('project', 'project_name'),
    ('projectType', 'project_type_name'),
    ('projectConfig', 'project_name'),
    ('projectConfig', 'project_address'),
    ('projectConfig', 'remark'),
    ('fieldConfig', 'field_key'),
    ('fieldConfig', 'field_name'),
    ('wsMsgLog', 'title')
);

-- 关联下拉实体
UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'dept',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'user' AND field_key = 'dept_id';

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'dept',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'dept' AND field_key = 'parent_id';

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'menu',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'menu' AND field_key = 'parent_id';

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'note',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'note' AND field_key = 'parent_id';

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'noteCategory',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'note' AND field_key = 'category_id';

UPDATE field_config
SET field_type = 'select',
    select_entity_key = 'user',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'wsMsgLog' AND field_key = 'target_user_id';

-- 字典字段
UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_user_sex',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'user' AND field_key = 'sex';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_normal_disable',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('user', 'status'),
    ('dept', 'status'),
    ('role', 'status'),
    ('menu', 'status'),
    ('dict', 'status'),
    ('dictData', 'status'),
    ('post', 'status')
);

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_show_hide',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'menu' AND field_key = 'visible';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_yes_no',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('dictData', 'is_default'),
    ('config', 'config_type')
);

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_menu_is_frame',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'menu' AND field_key = 'is_frame';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_menu_is_cache',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'menu' AND field_key = 'is_cache';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_menu_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'menu' AND field_key = 'menu_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_notice_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'notice' AND field_key = 'notice_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_notice_status',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'notice' AND field_key = 'status';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_oper_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'operLog' AND field_key = 'business_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_oper_status',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'operLog' AND field_key = 'status';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_operator_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'operLog' AND field_key = 'operator_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_common_status',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('loginLog', 'status'),
    ('jobLog', 'status'),
    ('noteCategory', 'status'),
    ('note', 'status')
);

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_role_data_scope',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'role' AND field_key = 'data_scope';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_job_group',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('job', 'job_group'),
    ('jobLog', 'job_group')
);

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_job_status',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'job' AND field_key = 'status';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_job_misfire_policy',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'job' AND field_key = 'misfire_policy';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_job_concurrent',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'job' AND field_key = 'concurrent';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_note_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'note' AND field_key = 'note_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_note_public',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'note' AND field_key = 'is_public';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'project_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE (entity_key, field_key) IN (
    ('project', 'project_type'),
    ('projectConfig', 'project_type')
);

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_client_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'project' AND field_key = 'project_client_side';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_ws_msg_type',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'wsMsgLog' AND field_key = 'msg_type';

UPDATE field_config
SET field_type = 'dict',
    dict_code = 'sys_ws_send_status',
    updated_time = UNIX_TIMESTAMP() * 1000
WHERE entity_key = 'wsMsgLog' AND field_key = 'send_status';
