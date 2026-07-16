# AI 客服极速准确方案

## 目标

当前客服链路的主要问题是平均耗时高、规则生成不稳定、回答准确率依赖大模型发挥。新的方案目标是把主链路从“AI 规划 + 规则生成”改成“本地意图路由 + 确定性工具 + 可选 AI 润色”。

核心目标：

- 常见问题 100ms 内响应。
- 商品、价格、热销、FAQ 查询 100ms 到 800ms 响应。
- 复杂问题 1s 到 3s 内首包响应，支持流式输出。
- 不让 AI 编造价格、库存、订单、账号、发票、退款、物流等敏感或实时数据。
- 自动生成规则降级为后台辅助能力，不再作为主客服链路。

## 总体架构

```text
用户问题
  ↓
ChatFastRouter 本地意图路由
  ↓
ChatToolRouter 工具分发
  ↓
确定性工具执行
  ↓
AnswerComposer 模板回答 / 可选 AI 润色
  ↓
结构化响应给前端
```

主链路不默认调用大模型。只有低置信度、长文本理解、多个检索结果需要总结时才调用模型。

## 分层响应策略

### P0 秒回

目标耗时：10ms 到 100ms。

适用场景：

- 问候和能力介绍。
- 订单中心跳转。
- 账号中心跳转。
- 购物车跳转。
- 转人工。
- 隐私数据拒答。

示例：

```text
用户：查询我的订单
系统：订单信息涉及账号隐私，请先登录账号，在“我的订单”页面查看详情。是否需要为您打开订单中心？
动作：打开订单中心
```

### P1 快回

目标耗时：100ms 到 800ms。

适用场景：

- 商品搜索。
- 价格查询。
- 热销排行。
- FAQ/知识库检索。
- 帮助中心入口。

这些问题走数据库、商品接口或 FAQ 检索，不调用大模型。

### P2 慢回

目标耗时：1s 到 3s。

适用场景：

- 用户问题很长，需要抽取关键参数。
- 同时命中多个知识库，需要综合回答。
- 意图低置信度，需要 AI 分类。
- 复杂产品选型，需要自然语言整理。

P2 必须流式返回阶段状态：

```text
正在理解问题
正在查询商品
正在整理回答
```

## 固定意图集合

第一版只保留明确可执行的意图，不做开放式动作。

```text
GREETING
PRODUCT_SEARCH
PRICE_QUERY
LIST
RECOMMEND
FAQ_HELP
ORDER_REDIRECT
ACCOUNT_REDIRECT
CART_REDIRECT
RFQ_HANDOFF
AFTER_SALES_HANDOFF
SHIPPING_HELP
HUMAN_HANDOFF
GENERAL_KNOWLEDGE
UNKNOWN
```

意图越少，准确率越高，测试越容易。

## 本地意图路由

新增 `ChatFastRouter`，先用关键词、正则、业务词典判断高置信意图。

示例规则：

```text
你好 / 你是谁 / 你能做什么
→ GREETING

我的订单 / 查询订单 / 订单状态 / 这个邮箱下的订单
→ ORDER_REDIRECT

账号资料 / 邮箱绑定 / 我的账号
→ ACCOUNT_REDIRECT

购物车 / 去结算
→ CART_REDIRECT

价格 / 多少钱 / 报价 / 最便宜 / 最高价
→ PRICE_QUERY

销量最高 / 热销 / 最畅销
→ LIST + {"sort":"sales:desc"}

有没有 / 找一下 / SKU / 型号 / 连接器 / 线缆 / 适配器
→ PRODUCT_SEARCH

退款 / 退货 / 保修 / 发票 / 支付失败 / 优惠券 / FAQ
→ FAQ_HELP

批量采购 / BOM / 定制 / 询价 / 报价单
→ RFQ_HANDOFF

坏了 / 错发 / 少件 / 质量问题 / 投诉
→ AFTER_SALES_HANDOFF
```

只有路由结果是 `UNKNOWN` 或置信度低时，才调用 AI 做 JSON 意图分类。

## 工具层设计

新增 `ChatToolRouter`，根据意图调用工具。

```text
PRODUCT_SEARCH      -> ProductSearchTool
PRICE_QUERY         -> PriceQueryTool
LIST                -> ProductListTool（支持 sort/filter）
RECOMMEND           -> RecommendTool
FAQ_HELP            -> FaqSearchTool
ORDER_REDIRECT      -> RedirectTool
ACCOUNT_REDIRECT    -> RedirectTool
CART_REDIRECT       -> RedirectTool
RFQ_HANDOFF         -> HandoffTool
AFTER_SALES_HANDOFF -> HandoffTool
SHIPPING_HELP       -> FaqSearchTool + Template
GENERAL_KNOWLEDGE   -> KnowledgeSearchTool
UNKNOWN             -> AiFallbackTool
```

工具返回统一结构：

```java
public class ChatToolResult {
    private String intent;
    private String answer;
    private List<ChatProduct> products;
    private List<ChatFaqPage> faqPages;
    private List<ChatFaqCategory> faqCategories;
    private List<ChatRecommendation> recommendations;
    private List<ChatAction> actions;
    private boolean needAiCompose;
    private boolean needHuman;
    private int confidence;
}
```

## 模板优先回答

大部分客服回答不需要大模型。

### 问候模板

```text
您好，我是 Elecbee AI 客服，可以帮您进行商品搜索、连接器/线缆/射频/电源类产品选型、价格库存引导、订单与物流帮助、FAQ 查询和售后信息收集。
```

### 订单隐私模板

```text
订单信息涉及账号隐私，请先登录账号，在“我的订单”页面查看详情。是否需要为您打开订单中心？
```

### 账号隐私模板

```text
账号信息涉及隐私，请先登录后在账号中心查看。是否需要为您打开账号中心？
```

### 商品搜索模板

```text
为您找到 {count} 个相关商品，您可以先查看下方商品卡片。
如果需要更精准匹配，请补充接口类型、公母头、针数、线长或应用设备。
```

### 商品为空模板

```text
暂时没有找到完全匹配的商品。您可以补充接口类型、型号、SKU、图片或应用设备，我再帮您缩小范围；也可以转人工客服协助选型。
```

### 售后模板

```text
这个问题需要人工客服核实。请提供订单号、商品 SKU、问题描述、清晰照片或视频、包装照片、收货时间以及是否已安装或使用。
```

## 前端响应协议

保留现有前端架构，只扩展响应字段。

```ts
export interface ChatAction {
  type: 'open_url' | 'send_message' | 'handoff';
  label: string;
  url?: string;
  text?: string;
}

export interface ChatAskResponse {
  sessionId: string;
  answer: string;
  intent: string;
  products: ChatProduct[];
  faqPages: ChatFaqPage[];
  faqCategories: ChatFaqCategory[];
  recommendations: ChatRecommendation[];
  actions: ChatAction[];
  needHuman: boolean;
}
```

订单中心示例：

```json
{
  "answer": "订单信息涉及账号隐私，请先登录账号，在“我的订单”页面查看详情。是否需要为您打开订单中心？",
  "intent": "ORDER_REDIRECT",
  "actions": [
    {
      "type": "open_url",
      "label": "打开订单中心",
      "url": "/zh_cn/user/orders"
    }
  ]
}
```

## 多轮动作

第一阶段采用前端直接执行动作。

适合：

- 打开订单中心。
- 打开账号中心。
- 打开购物车。
- 打开商品页。
- 打开 FAQ。

不需要二次请求后端。

第二阶段再做后端确认动作。

适合：

- 取消订单。
- 提交退款。
- 创建询价单。
- 修改地址。
- 绑定账号。

这类动作需要 `pendingActionId`，后端校验 session 和权限后再执行。

## 主站登录态和私密数据预留

后续会接入主站 token，用于查询订单、物流、地址、发票、售后单等账号相关数据。这个 token 是请求电商平台接口使用的凭证，客服后端只负责透传，不负责判断 token 是否合法。这个能力必须提前预留，但第一版不要直接把私密数据交给 AI 自由回答。

### 设计原则

- token 只在服务端工具层透传给电商平台接口，客服后端不做合法性校验。
- AI 不直接拿 token，不直接拼接订单、地址、手机号、邮箱、支付记录等原始隐私数据。
- 订单、物流、账号、发票、售后等私密查询必须走确定性工具。
- 工具返回给 AI 的内容必须脱敏和摘要化。
- 电商平台接口返回 token 失效、未登录、权限不足时，统一返回登录/订单中心动作。

### 请求协议预留

第一版可以先不启用真实查询，但接口字段先预留。

```ts
export interface ChatAskRequest {
  sessionId?: string;
  question: string;
  locale?: string;
  pageUrl?: string;
  authContext?: {
    hasMainSiteToken: boolean;
    mainSiteToken?: string;
  };
}
```

普通 HTTP 请求可使用 Header：

```http
POST /chat/ask
Authorization: Bearer 后台JWT
X-Main-Site-Token: 主站token
```

前台客服如果通过浏览器 WebSocket 嵌入，无法稳定添加自定义 Header，可以由宿主站通过 iframe query 或 postMessage 传入，再放入 `authContext.mainSiteToken`。后端收到后只交给 `MainSiteClient` 调用电商平台接口，不写日志、不进 AI prompt。

当前实现中已支持 HTTP Header `X-Main-Site-Token` 和请求体 `authContext.mainSiteToken` 两种来源。后端只把 token 透传给 Elecbee 私域客户端，不做合法性校验，不写入 `chat_tool_log`，也不会拼入 AI prompt。

### 私密工具预留

新增工具时按下面边界拆分：

```text
ORDER_REDIRECT       -> 未登录/第一版默认打开订单中心
ORDER_QUERY          -> 已登录后查询订单概要
ORDER_DETAIL_QUERY   -> 查询指定订单详情，需要订单号或明确上下文
LOGISTICS_QUERY      -> 查询物流轨迹
ACCOUNT_QUERY        -> 查询账号概要，严格脱敏
INVOICE_QUERY        -> 查询发票状态
AFTER_SALES_QUERY    -> 查询售后单状态
```

建议新增包：

```text
com.xiaohe.chat.integration.mainsite
  MainSiteAuthContext
  MainSiteTokenResolver
  MainSiteClient
  MainSiteOrderClient
  MainSiteAccountClient

com.xiaohe.chat.tool.privateinfo
  OrderQueryTool
  OrderDetailQueryTool
  LogisticsQueryTool
  AccountQueryTool
  InvoiceQueryTool
  AfterSalesQueryTool
```

### 私密查询返回格式

工具返回的数据要区分“给前端展示”和“给 AI 总结”。给 AI 的数据必须是摘要和脱敏字段。

```java
public class ChatPrivateToolResult {
    private String intent;
    private boolean authenticated;
    private boolean authorized;
    private String safeSummary;
    private List<ChatAction> actions;
    private Map<String, Object> displayData;
    private boolean needAiCompose;
}
```

订单概要示例：

```json
{
  "intent": "ORDER_QUERY",
  "authenticated": true,
  "authorized": true,
  "safeSummary": "用户最近有 3 个订单，其中 1 个待付款、1 个运输中、1 个已完成。",
  "displayData": {
    "orders": [
      {
        "orderNoMasked": "EB2026****8912",
        "status": "运输中",
        "createdAt": "2026-06-30",
        "totalAmount": "已隐藏",
        "detailUrl": "/zh_cn/user/orders/EB2026****8912"
      }
    ]
  },
  "actions": [
    {
      "type": "open_url",
      "label": "查看订单详情",
      "url": "/zh_cn/user/orders"
    }
  ]
}
```

### 多轮订单查询流程

```text
用户：帮我查一下订单
系统：检测是否有主站登录态

无 token：
  返回 ORDER_REDIRECT + 打开登录/订单中心动作

有 token：
  调用 OrderQueryTool
  返回最近订单概要 + 订单中心动作

用户：第二个订单物流到哪了
系统：从会话上下文解析“第二个订单”
  调用 LogisticsQueryTool
  返回脱敏物流摘要 + 详情页动作
```

### 日志和安全

必须记录工具调用，但不能记录原始 token 和完整隐私数据。

建议 `chat_tool_log` 追加字段：

```sql
ALTER TABLE chat_tool_log
    ADD COLUMN auth_state VARCHAR(32) DEFAULT NULL COMMENT '登录态：ANONYMOUS/AUTHENTICATED/TOKEN_EXPIRED',
    ADD COLUMN private_tool TINYINT NOT NULL DEFAULT 0 COMMENT '是否私密数据工具',
    ADD COLUMN external_trace_id VARCHAR(128) DEFAULT NULL COMMENT '主站接口追踪ID',
    ADD COLUMN sanitized TINYINT NOT NULL DEFAULT 1 COMMENT '结果是否已脱敏';
```

日志规则：

- 不记录主站 token。
- 不记录完整订单号、手机号、邮箱、地址、支付流水。
- 错误信息只记录错误码和追踪 ID。
- 私密工具默认 `needAiCompose=false`，除非已生成 `safeSummary`。

当前执行状态：

- 已新增 `ElecbeePrivateClient` 和 `ElecbeePrivateResult`，支持订单列表、订单详情、物流查询三个私域入口。
- 已新增配置项 `elecbee.orderListPath`、`elecbee.orderDetailPath`、`elecbee.logisticsPath`、`elecbee.privateTokenHeaderName`。路径为空时不请求主站，返回订单中心/人工动作。
- 本地快速路由已将订单列表、订单详情、物流问题分别识别为 `ORDER_QUERY`、`ORDER_DETAIL_QUERY`、`LOGISTICS_QUERY`。
- `chat_tool_log.question` 已对订单号、手机号、邮箱做脱敏；主站 token 不入日志、不进 AI。

## 后端模块拆分

建议在 `xiaohe-chat` 中新增以下包：

```text
com.xiaohe.chat.engine.fast
  ChatFastRouter
  ChatIntent
  ChatIntentResult
  ChatKeywordDictionary

com.xiaohe.chat.tool
  ChatTool
  ChatToolRouter
  ChatToolResult
  ProductSearchTool
  PriceQueryTool
  BestSellingTool
  FaqSearchTool
  KnowledgeSearchTool
  RedirectTool
  HandoffTool
  AiFallbackTool

com.xiaohe.chat.compose
  AnswerComposer
  AnswerTemplateService

com.xiaohe.chat.telemetry
  ChatToolLogService
  ChatLatencyTracker
```

`ChatAssistantServiceImpl` 只做编排，不再堆所有逻辑。

## 数据库建议

保留：

- `chat_category`
- `chat_prompt`
- `chat_knowledge`
- `chat_rule`
- `chat_conversation_log`
- `chat_rule_match_log`

新增：

```sql
CREATE TABLE chat_tool_log (
    tool_log_id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '工具日志ID',
    session_id VARCHAR(128) DEFAULT NULL COMMENT '会话ID',
    question VARCHAR(2000) NOT NULL COMMENT '用户提问',
    intent VARCHAR(64) DEFAULT NULL COMMENT '意图',
    tool_name VARCHAR(64) NOT NULL COMMENT '工具名称',
    success TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功',
    result_count INT DEFAULT 0 COMMENT '结果数量',
    latency_ms INT DEFAULT NULL COMMENT '耗时',
    error_message VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
    created_at DATETIME NOT NULL COMMENT '创建时间',
    INDEX idx_session_id (session_id),
    INDEX idx_intent (intent),
    INDEX idx_tool_name (tool_name),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI客服工具调用日志';
```

后续可新增：

```text
chat_knowledge_embedding
chat_faq_snapshot
chat_eval_case
chat_eval_result
```

## 准确率策略

### 来源绑定

回答必须绑定来源：

- 商品来自商品接口。
- 价格来自商品接口。
- FAQ 来自 FAQ/知识库。
- 订单隐私不直接答，只跳转。
- 售后结果不承诺，只收集信息。

### 低置信度处理

如果满足任一条件，避免硬答：

- 意图置信度低。
- 商品结果为空。
- FAQ 没召回。
- 用户要求账号/订单/支付隐私数据。
- 用户要求确定赔付、退款金额、库存、交期。

处理方式：

```text
补充问题 / 打开相关页面 / 转人工
```

### 词典维护

维护电商专用词典：

```text
接口词：SMA、BNC、USB、Type-C、DIN、D-Sub、N型、TNC、MCX、MMCX
商品词：连接器、转接头、适配器、线缆、开发板、充电器、电源适配器
动作词：价格、库存、热销、推荐、退货、物流、发票、优惠券、订单
隐私词：我的订单、邮箱下订单、账号资料、地址、支付记录、发票抬头
```

## 性能优化

### 缓存

建议缓存：

- FAQ 分类。
- FAQ 热门页面。
- 首页推荐商品。
- 热销商品。
- 商品类目树。
- 关键词词典。
- 最近 3 到 5 轮会话摘要。

缓存方式：

- 单机先用 Caffeine。
- 多实例再用 Redis。

### 并行

复杂问题可以并行：

```text
商品搜索
FAQ 检索
知识库检索
```

谁先高置信命中，就优先返回；其他结果用于补充建议。

### AI 调用控制

默认不调用 AI。

调用 AI 的条件：

- `UNKNOWN`。
- 长问题。
- 多个检索结果需要总结。
- 用户明确要求解释/比较/推荐理由。

AI 调用必须设置超时，例如 3 秒。超时就返回模板和结构化结果。

## 自动生成规则的新定位

自动生成规则不再进入主客服链路。

新定位：

- 后台运营辅助。
- 根据未命中问题推荐规则草稿。
- 人工审核后启用。

不建议：

- 每个未命中问题都自动生成规则。
- 让 AI 直接决定规则是否上线。
- 用规则生成替代意图路由。

## 实施计划

### 第一阶段：极速主链路

目标：明显降低平均耗时。

任务：

1. 新增 `ChatFastRouter`。
2. 新增固定 `ChatIntent`。
3. 新增 `ChatToolRouter`。
4. 商品、价格、热销、FAQ、跳转、转人工工具化。
5. 默认不调用 AI。
6. 前端支持 `actions`。
7. 记录工具耗时日志。

验收：

- 问候、订单跳转、账号跳转 < 100ms。
- 商品搜索、价格查询、FAQ < 800ms。
- 常见问题不调用 AI。

当前执行状态：

- 已新增 `ChatFastRouter` 和固定 `ChatIntent`。
- 已将问候、订单跳转、账号跳转、购物车、转人工、商品搜索、价格查询、热销、推荐、FAQ 接入本地快速链路。
- 已保留旧规则和 AI fallback 作为低置信度、复杂问题、上下文追问的兜底链路。
- 已新增 `actions` 响应字段，前台客服已渲染动作按钮。
- 已预留 `authContext.mainSiteToken`，仅用于后端后续透传给电商平台接口，不校验、不落库、不进入 AI prompt。
- 已新增 `chat_tool_log` 和 `20260701_chat_tool_log.sql`，记录工具、意图、耗时、结果数、登录态和脱敏状态。
- 已接入订单/物流私域查询占位客户端；真实主站接口路径未配置前，仍返回订单中心/转人工动作，不编造订单状态。

### 第二阶段：准确率增强

目标：减少误判和空回答。

任务：

1. 补充电商词典。
2. 建立 100 到 300 条真实问题评测集。
3. 每次发布跑意图准确率。
4. 增加低置信度转人工策略。
5. 完善 FAQ/知识库内容。

验收：

- 常见意图准确率 > 90%。
- 隐私数据误答率 = 0。
- 商品/FAQ 空结果有合理追问或转人工。

当前执行状态：

- 已补充第一批本地电商词典：端子、接插件、开发板、传感器、继电器、开关、RF 等商品词。
- 已将退款/退货/取消订单/运费/配送/发票/保修/优惠券等政策类问题优先路由到 FAQ。
- 已将投诉、错发、少件、破损、质量问题、无法使用等高风险售后问题优先转人工。
- 已新增 `ChatFastRouterTest` 作为第一批意图评测集，覆盖常见意图和上下文追问不抢答场景。

### 第三阶段：RAG 和向量检索

目标：提高复杂 FAQ 和选型问题准确率。

任务：

1. 增加知识库 embedding。
2. 离线构建向量。
3. 商品类目和 FAQ 定时同步。
4. AI 只基于检索结果总结。

验收：

- 复杂 FAQ 召回率提升。
- AI 回答必须有知识来源。
- 仍然保持 P0/P1 不调用 AI。

当前执行状态：

- 已先落地 RAG 安全边界：知识型兜底没有知识库片段、商品、FAQ、推荐等结构化工具结果时，不调用 AI 自由生成。
- 无检索依据的问题统一返回需人工确认，并提供转人工动作。
- 有知识库片段时继续允许 AI 基于片段组织客服话术，响应保留 `references` 来源。
- 向量 embedding 和离线索引尚未接入，当前仍使用已有关键词/字段检索作为召回层。

## 验收指标

性能：

```text
P50 < 500ms
P90 < 1500ms
P99 < 5000ms
P0 场景 < 100ms
AI 调用占比 < 20%
```

准确率：

```text
常见意图准确率 > 90%
隐私数据误答率 = 0
商品查询结果可追踪到商品接口
FAQ 回答可追踪到知识库或 FAQ
低置信度问题不硬答
```

运营：

```text
可查看每次工具调用耗时
可查看意图命中分布
可查看 AI 调用占比
可查看未命中问题
可查看转人工原因
```

## 结论

新的客服系统应该是工具型 Agent，而不是规则生成器。

主链路要变成：

```text
用户问题 -> 本地意图路由 -> 工具查询 -> 模板/可选AI润色 -> 返回
```

而不是：

```text
用户问题 -> AI 规划 -> 规则匹配 -> AI 兜底 -> 生成规则
```

这样才能同时提高响应速度和准确率。
