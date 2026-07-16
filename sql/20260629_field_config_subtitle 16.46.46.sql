SET @add_subtitle = (
    SELECT IF(
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE()
              AND TABLE_NAME = 'field_config'
              AND COLUMN_NAME = 'subtitle'
        ),
        'SELECT ''field_config.subtitle already exists''',
        'ALTER TABLE `field_config` ADD COLUMN `subtitle` text DEFAULT NULL COMMENT ''下拉实体副标题字段'' AFTER `select_label_field`'
    )
);
PREPARE stmt_add_subtitle FROM @add_subtitle;
EXECUTE stmt_add_subtitle;
DEALLOCATE PREPARE stmt_add_subtitle;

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
    subtitle,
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
('fieldConfig', 'subtitle', '下拉副标题字段', NULL, 'text', NULL, NULL, NULL, NULL, NULL, NULL, 20, 200, 0, 1, 1, UNIX_TIMESTAMP('2026-06-29 00:00:00') * 1000, 1, UNIX_TIMESTAMP('2026-06-29 00:00:00') * 1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name),
    field_type = VALUES(field_type),
    sort = VALUES(sort),
    width = VALUES(width),
    is_visible = VALUES(is_visible),
    updated_by = VALUES(updated_by),
    updated_time = VALUES(updated_time);
