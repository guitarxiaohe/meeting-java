-- project_type 动态实体元数据导入
-- 适配字段结构：
-- type_id, type_name, type_code, status, sort_order, remark,
-- create_by, create_time, update_by, update_time

-- 1) 注册实体
INSERT INTO entity_config (
    entity_key,
    entity_name,
    table_name,
    description,
    sort,
    is_visible,
    created_time,
    updated_time
)
SELECT
    'projectType',
    '项目类型',
    'project_type',
    '项目类型管理',
    19,
    1,
    UNIX_TIMESTAMP() * 1000,
    UNIX_TIMESTAMP() * 1000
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
    sort = VALUES(sort),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);

-- 2) 清理旧字段结构遗留的 projectType 元数据
DELETE FROM field_config
WHERE entity_key = 'projectType'
  AND field_key NOT IN (
      'type_id',
      'type_name',
      'type_code',
      'status',
      'sort_order',
      'remark',
      'create_by',
      'create_time',
      'update_by',
      'update_time'
  );

-- 3) 导入字段配置
INSERT INTO field_config (
    entity_key,
    field_key,
    field_name,
    field_type,
    field_role,
    dict_code,
    select_entity_key,
    select_value_field,
    select_label_field,
    sort,
    is_fuzzy_search,
    is_visible,
    created_time,
    updated_time,
    fixed
)
VALUES
    ('projectType', 'type_id', '类型ID', 'number', NULL, NULL, NULL, NULL, NULL, 1, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'type_name', '类型名称', 'input', NULL, NULL, NULL, NULL, NULL, 2, 1, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'type_code', '类型编码', 'input', NULL, NULL, NULL, NULL, NULL, 3, 1, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'status', '状态', 'dict', NULL, 'sys_normal_disable', NULL, NULL, NULL, 4, 0, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'sort_order', '排序', 'number', NULL, NULL, NULL, NULL, NULL, 5, 0, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'remark', '备注说明', 'textarea', NULL, NULL, NULL, NULL, NULL, 6, 1, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'create_by', '创建人', 'by', 'createUser', NULL, NULL, NULL, NULL, 7, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'create_time', '创建时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 8, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'update_by', '修改人', 'by', 'updateUser', NULL, NULL, NULL, NULL, 9, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL),
    ('projectType', 'update_time', '修改时间', 'datetime', NULL, NULL, NULL, NULL, NULL, 10, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name),
    field_type = VALUES(field_type),
    field_role = VALUES(field_role),
    dict_code = VALUES(dict_code),
    select_entity_key = VALUES(select_entity_key),
    select_value_field = VALUES(select_value_field),
    select_label_field = VALUES(select_label_field),
    sort = VALUES(sort),
    is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time),
    fixed = VALUES(fixed);
