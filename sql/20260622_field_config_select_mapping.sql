SET @add_select_value_field = (
    SELECT IF(
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE()
              AND TABLE_NAME = 'field_config'
              AND COLUMN_NAME = 'select_value_field'
        ),
        'SELECT ''field_config.select_value_field already exists''',
        'ALTER TABLE `field_config` ADD COLUMN `select_value_field` varchar(100) DEFAULT NULL COMMENT ''下拉实体真实值字段'''
    )
);
PREPARE stmt_add_select_value_field FROM @add_select_value_field;
EXECUTE stmt_add_select_value_field;
DEALLOCATE PREPARE stmt_add_select_value_field;

SET @add_select_label_field = (
    SELECT IF(
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE()
              AND TABLE_NAME = 'field_config'
              AND COLUMN_NAME = 'select_label_field'
        ),
        'SELECT ''field_config.select_label_field already exists''',
        'ALTER TABLE `field_config` ADD COLUMN `select_label_field` varchar(100) DEFAULT NULL COMMENT ''下拉实体展示字段'''
    )
);
PREPARE stmt_add_select_label_field FROM @add_select_label_field;
EXECUTE stmt_add_select_label_field;
DEALLOCATE PREPARE stmt_add_select_label_field;

INSERT INTO field_config (
    entity_key,
    field_key,
    field_name,
    label_key,
    field_type,
    field_role,
    dict_code,
    select_entity_key,
    select_value_field,
    select_label_field,
    sort,
    width,
    is_fuzzy_search,
    is_visible,
    created_by,
    created_time,
    updated_by,
    updated_time,
    fixed
) VALUES
('fieldConfig', 'select_value_field', '下拉实体真实值字段', NULL, 'input', NULL, NULL, NULL, NULL, NULL, 18, 200, 0, 1, 1, UNIX_TIMESTAMP('2026-06-22 00:00:00') * 1000, 1, UNIX_TIMESTAMP('2026-06-22 00:00:00') * 1000, NULL),
('fieldConfig', 'select_label_field', '下拉实体展示字段', NULL, 'input', NULL, NULL, NULL, NULL, NULL, 19, 200, 0, 1, 1, UNIX_TIMESTAMP('2026-06-22 00:00:00') * 1000, 1, UNIX_TIMESTAMP('2026-06-22 00:00:00') * 1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name),
    field_type = VALUES(field_type),
    sort = VALUES(sort),
    width = VALUES(width),
    is_visible = VALUES(is_visible),
    updated_by = VALUES(updated_by),
    updated_time = VALUES(updated_time);
