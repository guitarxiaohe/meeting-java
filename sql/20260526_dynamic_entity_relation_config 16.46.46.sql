CREATE TABLE IF NOT EXISTS `entity_relation_config` (
    `id` bigint(20) NOT NULL AUTO_INCREMENT,
    `parent_entity_key` varchar(100) NOT NULL COMMENT '主实体 key',
    `child_entity_key` varchar(100) NOT NULL COMMENT '子实体 key',
    `parent_field_key` varchar(100) NOT NULL COMMENT '主表关联字段',
    `child_field_key` varchar(100) NOT NULL COMMENT '子表关联字段',
    `sheet_name` varchar(100) DEFAULT NULL COMMENT '导入导出 sheet 名',
    `sort` int(11) DEFAULT 0 COMMENT '排序',
    `is_enabled` tinyint(1) DEFAULT 1 COMMENT '是否启用',
    `created_by` bigint(20) DEFAULT NULL COMMENT '创建人',
    `created_time` bigint(20) DEFAULT NULL COMMENT '创建时间',
    `updated_by` bigint(20) DEFAULT NULL COMMENT '更新人',
    `updated_time` bigint(20) DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_parent_child_field` (`parent_entity_key`, `child_entity_key`, `child_field_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='动态实体主子表关系配置表';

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

SELECT COUNT(*) AS entity_relation_config_exists
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'entity_relation_config';

SELECT COUNT(*) AS select_value_field_exists
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'field_config'
  AND COLUMN_NAME = 'select_value_field';

SELECT COUNT(*) AS select_label_field_exists
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'field_config'
  AND COLUMN_NAME = 'select_label_field';
