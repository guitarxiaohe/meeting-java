-- ============================================================
-- 个人主页小程序 — 数据库初始化脚本
-- ============================================================

-- 微信用户表
CREATE TABLE IF NOT EXISTS `wx_user` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `open_id`     VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '微信open_id',
    `name`        VARCHAR(100)          DEFAULT NULL COMMENT '昵称/姓名',
    `avatar`      VARCHAR(500)          DEFAULT NULL COMMENT '头像URL',
    `phone`       VARCHAR(20)           DEFAULT NULL COMMENT '手机号',
    `email`       VARCHAR(100)          DEFAULT NULL COMMENT '邮箱',
    `gender`      VARCHAR(4)            DEFAULT NULL COMMENT '性别：男/女',
    `bio`         TEXT                  DEFAULT NULL COMMENT '个人简介',
    `create_time` DATETIME              DEFAULT NULL,
    `update_time` DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='微信用户表';

-- 项目展示表
CREATE TABLE IF NOT EXISTS `wx_project` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `title`       VARCHAR(200) NOT NULL COMMENT '项目标题',
    `description` TEXT                  DEFAULT NULL COMMENT '项目描述',
    `cover_image` VARCHAR(500)          DEFAULT NULL COMMENT '封面图URL',
    `tags`        VARCHAR(500)          DEFAULT NULL COMMENT '标签（逗号分隔）',
    `url`         VARCHAR(500)          DEFAULT NULL COMMENT '项目链接',
    `sort_order`  INT                   DEFAULT 0 COMMENT '排序号',
    `create_time` DATETIME              DEFAULT NULL,
    `update_time` DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目展示表';

-- 经历表（工作/生活经历时间线）
CREATE TABLE IF NOT EXISTS `wx_experience` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `title`       VARCHAR(200) NOT NULL COMMENT '经历标题',
    `company`     VARCHAR(200)          DEFAULT NULL COMMENT '公司/组织名称',
    `start_date`  VARCHAR(10)           DEFAULT NULL COMMENT '开始日期',
    `end_date`    VARCHAR(10)           DEFAULT NULL COMMENT '结束日期（空表示至今）',
    `description` TEXT                  DEFAULT NULL COMMENT '经历描述',
    `sort_order`  INT                   DEFAULT 0 COMMENT '排序号',
    `create_time` DATETIME              DEFAULT NULL,
    `update_time` DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经历表';

-- 关于我表（单例，只有一条记录）
CREATE TABLE IF NOT EXISTS `wx_about` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT,
    `content`     TEXT                  DEFAULT NULL COMMENT '关于我内容（支持HTML/文本）',
    `update_time` DATETIME              DEFAULT NULL,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关于我表';

-- 种子数据
INSERT INTO `wx_user` (`id`, `open_id`, `name`, `bio`, `create_time`)
VALUES (1, 'default', 'XiaoHe', '全栈开发者 / 热爱技术 / 持续学习', NOW());

INSERT INTO `wx_about` (`id`, `content`, `update_time`)
VALUES (1, '<p>你好，我是 XiaoHe，一名全栈开发者。</p><p>热爱编程、设计和创造有价值的产品。</p>', NOW());
