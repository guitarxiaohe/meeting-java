-- 用户个性化设置表
create table sys_user_settings (
    id            bigint(20)      not null auto_increment    comment '主键',
    user_id       bigint(20)      not null                   comment '用户ID',
    setting_key   varchar(100)    not null                   comment '设置键',
    setting_value varchar(500)    default ''                  comment '设置值',
    create_by     varchar(64)     default '',
    create_time   datetime,
    update_by     varchar(64)     default '',
    update_time   datetime,
    primary key (id),
    unique key uk_user_key (user_id, setting_key)
) engine=innodb auto_increment=1 comment='用户个性化设置表';
