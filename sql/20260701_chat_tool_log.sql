-- 工具调用日志：记录 AI 客服 V2 确定性工具耗时、命中和错误
CREATE TABLE IF NOT EXISTS chat_tool_log (
    tool_log_id      BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '工具日志ID',
    session_id       VARCHAR(128)  DEFAULT NULL COMMENT '会话ID',
    question         VARCHAR(2000) NOT NULL COMMENT '用户提问',
    intent           VARCHAR(64)   DEFAULT NULL COMMENT '意图',
    tool_name        VARCHAR(64)   NOT NULL COMMENT '工具名称',
    success          TINYINT       NOT NULL DEFAULT 1 COMMENT '是否成功',
    result_count     INT           DEFAULT 0 COMMENT '结果数量',
    latency_ms       INT           DEFAULT NULL COMMENT '耗时',
    error_message    VARCHAR(500)  DEFAULT NULL COMMENT '错误信息',
    auth_state       VARCHAR(32)   DEFAULT NULL COMMENT '登录态：ANONYMOUS/AUTHENTICATED/TOKEN_EXPIRED',
    private_tool     TINYINT       NOT NULL DEFAULT 0 COMMENT '是否私密数据工具',
    external_trace_id VARCHAR(128) DEFAULT NULL COMMENT '主站接口追踪ID',
    sanitized        TINYINT       NOT NULL DEFAULT 1 COMMENT '结果是否已脱敏',
    created_at       DATETIME      NOT NULL COMMENT '创建时间',
    INDEX idx_session_id (session_id),
    INDEX idx_intent (intent),
    INDEX idx_tool_name (tool_name),
    INDEX idx_created_at (created_at),
    INDEX idx_private_tool (private_tool)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI客服工具调用日志';
