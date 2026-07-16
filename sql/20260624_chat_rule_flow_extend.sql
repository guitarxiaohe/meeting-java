-- ============================================
-- 扩展 chat_rule 表：支持 Easy Rules + LiteFlow
-- 执行时间：2026-06-24
-- ============================================

-- 1. 扩展 chat_rule 表
ALTER TABLE chat_rule ADD COLUMN rule_type VARCHAR(32) DEFAULT 'SIMPLE' COMMENT '规则类型：SIMPLE-简单匹配 / COMPLEX-复杂脚本';
ALTER TABLE chat_rule ADD COLUMN condition_script TEXT COMMENT '自定义条件脚本（Groovy/SpEL），rule_type=COMPLEX 时使用';
ALTER TABLE chat_rule ADD COLUMN action_script TEXT COMMENT '自定义动作脚本';
ALTER TABLE chat_rule ADD COLUMN fact_mapping TEXT COMMENT '事实映射 JSON，定义从 ChatAskRequest 提取哪些事实';
ALTER TABLE chat_rule ADD COLUMN flow_code VARCHAR(64) COMMENT '关联的 LiteFlow 流程编码';
ALTER TABLE chat_rule ADD COLUMN description TEXT COMMENT '规则描述';

-- 2. 创建 chat_flow 表（LiteFlow 流程定义）
CREATE TABLE IF NOT EXISTS chat_flow (
    flow_id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '流程 ID',
    flow_code VARCHAR(64) NOT NULL COMMENT '流程编码',
    flow_name VARCHAR(128) COMMENT '流程名称',
    chain_el TEXT NOT NULL COMMENT 'LiteFlow EL 表达式',
    description TEXT COMMENT '流程描述',
    status TINYINT DEFAULT 1 COMMENT '状态：1-启用 / 0-禁用',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_flow_code (flow_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='LiteFlow 流程定义表';

-- 3. 插入默认流程
INSERT INTO chat_flow (flow_code, flow_name, chain_el, description, status) VALUES
('priceQueryFlow', '价格查询流程', 'THEN(keywordExtractor, productSearcher, priceCalculator, answerFormatter)', '处理用户价格查询的完整流程', 1),
('productSearchFlow', '商品搜索流程', 'THEN(keywordExtractor, productSearcher, answerFormatter)', '处理用户商品搜索的流程', 1),
('faqHelpFlow', 'FAQ 帮助流程', 'THEN(faqSearcher, answerFormatter)', '处理用户 FAQ 查询的流程', 1),
('recommendFlow', '推荐查询流程', 'THEN(recommendationFetcher, answerFormatter)', '处理用户推荐查询的流程', 1);

-- 4. 更新现有规则的默认值
UPDATE chat_rule SET rule_type = 'SIMPLE' WHERE rule_type IS NULL;
UPDATE chat_rule SET description = CONCAT('规则：', rule_name) WHERE description IS NULL;

-- 5. 创建索引
CREATE INDEX idx_chat_rule_type ON chat_rule(rule_type);
CREATE INDEX idx_chat_rule_flow ON chat_rule(flow_code);
CREATE INDEX idx_chat_flow_status ON chat_flow(status);
