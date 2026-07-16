ALTER TABLE chat_question
  ADD COLUMN IF NOT EXISTS remark VARCHAR(500) DEFAULT NULL COMMENT '失败原因/备注' AFTER updated_at;

INSERT INTO field_config (entity_key, field_key, field_name, field_type, field_role, dict_code, select_entity_key, select_value_field, select_label_field, sort, width, is_fuzzy_search, is_visible, created_time, updated_time, fixed)
VALUES ('chatQuestion', 'remark', '备注', 'textarea', NULL, NULL, NULL, NULL, NULL, 13, 260, 1, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000, NULL)
ON DUPLICATE KEY UPDATE
    field_name = VALUES(field_name),
    field_type = VALUES(field_type),
    sort = VALUES(sort),
    width = VALUES(width),
    is_fuzzy_search = VALUES(is_fuzzy_search),
    is_visible = VALUES(is_visible),
    updated_time = VALUES(updated_time);
