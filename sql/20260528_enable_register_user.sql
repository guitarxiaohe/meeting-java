-- 开启账号自助注册功能
UPDATE sys_config
SET config_value = 'true',
    update_by = 'admin',
    update_time = NOW(),
    remark = '是否开启注册用户功能（true开启，false关闭）'
WHERE config_key = 'sys.account.registerUser';

-- 若缺少配置则补齐
INSERT INTO sys_config (
    config_name,
    config_key,
    config_value,
    config_type,
    create_by,
    create_time,
    update_by,
    update_time,
    remark
)
SELECT
    '账号自助-是否开启用户注册功能',
    'sys.account.registerUser',
    'true',
    'Y',
    'admin',
    NOW(),
    '',
    NULL,
    '是否开启注册用户功能（true开启，false关闭）'
WHERE NOT EXISTS (
    SELECT 1
    FROM sys_config
    WHERE config_key = 'sys.account.registerUser'
);
