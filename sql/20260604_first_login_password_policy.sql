-- 首次登录强制修改密码支持
-- 1. 用 pwd_update_date 标记用户是否已经完成首次改密
-- 2. 历史数据空值一次性回填，避免上线后旧账号被误判为首次登录

alter table sys_user
    add column if not exists pwd_update_date datetime null comment '密码最后更新时间' after login_date;

update sys_user
set pwd_update_date = sysdate()
where pwd_update_date is null
  and del_flag = '0';

insert into sys_config (config_name, config_key, config_value, config_type, create_by, create_time, update_by, update_time, remark)
select '用户管理-初始密码修改策略',
       'sys.account.initPasswordModify',
       '1',
       'Y',
       'admin',
       sysdate(),
       '',
       null,
       '0：初始密码修改策略关闭，没有任何提示，1：提醒用户，如果未修改初始密码，则在登录时就会提醒修改密码对话框'
where not exists (
    select 1
    from sys_config
    where config_key = 'sys.account.initPasswordModify'
);
