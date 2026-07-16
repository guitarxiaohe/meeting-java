-- field_config 新增宽度配置，供前端表格列宽直接使用
alter table field_config
    add column if not exists `width` int default 200 comment '列宽(px)' after `sort`;

update field_config
set `width` = 200
where `width` is null;
