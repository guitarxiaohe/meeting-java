-- ============================================================
-- Elecbee official site AI customer-service seed data
-- Source checked: https://elebee.co/zh_cn
-- Scope: chat_category, chat_prompt, chat_knowledge, chat_rule
-- Safe to rerun: every INSERT is guarded by WHERE NOT EXISTS.
-- Note: this script seeds product-line and help-center knowledge/rules,
--       not the full SKU catalog.
-- ============================================================

-- 1) Categories
INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'PRODUCT', '产品选型', '连接器、转接头、线缆组件、射频同轴、开发板、充电器等产品选型咨询。', '连接器,转接头,适配器,线缆,电缆组件,射频,同轴,开发板,充电器,connector,adapter,cable,RF,coaxial', 30, 1, 'admin', NOW(), 'Elecbee 官网商品线'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'PRODUCT');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'ORDER', '订单与支付', '下单、购物车、询价、批量采购、订单查询、支付、发票和订单修改相关问题。', '订单,下单,购物车,询价,报价,批量,支付,发票,订单查询,订单状态,order,payment,invoice,RFQ', 31, 1, 'admin', NOW(), 'Elecbee 订单支付'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'ORDER');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'SHIPPING', '物流配送', '发货时效、物流方式、运费、国际配送、订单追踪、清关和物流异常相关问题。', '物流,发货,配送,运费,国际配送,追踪,清关,快递,shipping,delivery,tracking,customs', 32, 1, 'admin', NOW(), 'Elecbee 物流配送'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'SHIPPING');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'AFTER_SALES', '售后服务', '退换货、退款、质量问题、缺件、错发、质保、人工客服相关问题。', '售后,退款,退货,换货,质量,缺件,错发,保修,人工客服,return,refund,warranty,support', 33, 1, 'admin', NOW(), 'Elecbee 售后服务'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'AFTER_SALES');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'HELP', '帮助中心', '账号、注册登录、密码、支付、优惠券、发票、订单修改、物流、退换货、保修等 FAQ 问题。', '帮助,FAQ,常见问题,账号,登录,注册,密码,支付,优惠券,发票,订单修改,help,account,coupon', 34, 1, 'admin', NOW(), 'Elecbee 帮助中心'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'HELP');

-- 2) Prompts
INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'Elecbee 官网客服总提示词',
    '面向 Elecbee 电气连接器与组件电商的总客服提示词。',
    '你是 Elecbee 的 AI 客服。Elecbee 官网定位为全系列电气连接器和组件供应商，商品线覆盖连接器、转接头/适配器、线缆组件、射频同轴、开发板、充电器及相关电子硬件周边。

回答规则：
1. 根据用户语言或 locale 回复：zh_cn 用简体中文，en 用英文。
2. 产品问题优先确认接口系列、公母头、针数/芯数、间距、安装方式、线长、线规、阻抗、频率、电压电流、功率、防水等级、应用场景、图片或链接。
3. 价格、库存、促销、运费、税费、交期、订单状态属于实时数据，不要编造；引导用户查看商品页、购物车、结算页、订单中心或联系人工客服。
4. 订单、账号、邮箱、地址、支付记录、发票抬头等属于用户私有数据，不要直接回答具体数据。
5. 帮助中心入口：中文 /zh_cn/faqs，英文 /en/faqs。涉及政策时优先引用 FAQ、订单页、结算页或人工客服确认。
6. 批量采购、BOM、定制线缆、非标规格、图纸确认、兼容性无法判断时，引导用户提供 SKU/型号、数量、图纸/照片、收货国家、目标交期并转人工客服。
7. 不夸大承诺，不编造库存、价格、认证、交期、退款金额或赔付结果。',
    'GENERAL',
    'Elecbee,官网,客服,总提示词,连接器,电气组件',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'Elecbee 官网客服总提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'Elecbee 规则生成提示词',
    '指导 AI 从未命中问题生成可执行规则，避免空固定回答。',
    '生成规则 JSON 时遵循：
1. 能用动态动作就不要生成空 ANSWER。
2. 商品搜索用 PRODUCT_SEARCH；商品列表用 LIST；价格/报价/多少钱用 PRICE_QUERY；销量/热销/畅销用 LIST + {"sort":"sales:desc"}；推荐/热门/猜你喜欢用 RECOMMEND；FAQ/帮助/售后政策用 FAQ_HELP。
3. 订单、账号、邮箱、地址、支付记录、发票抬头等用户私有数据，优先生成 ASK_REDIRECT 或 HANDOFF，不要生成 ANSWER，不要编造用户数据。
4. 查询我的订单、订单状态、某邮箱下订单、订单详情：生成 ASK_REDIRECT，answerTemplate=订单信息涉及账号隐私，请先登录账号，在“我的订单”页面查看详情。是否需要为您打开订单中心？ actionConfig={"redirectUrl":"/zh_cn/user/orders"}。
5. 账号资料、邮箱绑定、个人信息：生成 ASK_REDIRECT，answerTemplate=账号信息涉及隐私，请先登录后在账号中心查看。是否需要为您打开账号中心？ actionConfig={"redirectUrl":"/zh_cn/user/account"}。
6. 无法确认路径、强人工诉求、订单异常、支付异常、售后争议：生成 HANDOFF，并填写 answerTemplate。
7. ASK_REDIRECT、HANDOFF、ANSWER、FAQ_HELP 必须填写 answerTemplate；PRODUCT_SEARCH、PRICE_QUERY、LIST、RECOMMEND 的 answerTemplate 可为空。',
    'GENERAL',
    '规则生成,ASK_REDIRECT,HANDOFF,订单隐私,账号隐私',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'Elecbee 规则生成提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'Elecbee 产品选型提示词',
    '连接器、适配器、线缆、射频、充电器等商品咨询场景。',
    '当用户咨询产品选型：
1. 先复述需求，再指出缺失参数。
2. 连接器/转接头必须确认接口类型、公母头、针数、方向、键位/防呆、尺寸、安装方式和电气参数。
3. 线缆组件必须确认两端接口、线长、线规 AWG、芯数、屏蔽、线序、颜色、数量和应用环境。
4. 射频同轴必须确认接口系列、阻抗、频率范围、线缆类型、直头/弯头、长度、插损和设备场景。
5. 充电器/电源必须确认输入输出电压、电流、功率、插头规格、极性、快充协议和认证。
6. 信息不足时提出不超过 5 个关键问题，并建议上传图片或发送商品链接。',
    'PRODUCT',
    '产品选型,连接器,适配器,线缆,射频,充电器',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'Elecbee 产品选型提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'Elecbee 帮助中心与售后提示词',
    '帮助中心、订单、支付、物流、退款、质保场景。',
    '帮助/售后类问题：
1. 中文帮助中心 /zh_cn/faqs，英文帮助中心 /en/faqs。
2. 订单/物流问题收集订单号、注册邮箱、物流单号、收货国家和错误截图；不要公开或要求密码、CVV、完整卡号。
3. 支付/发票问题收集订单号、支付时间、支付方式、错误提示、发票信息和邮箱；最终以结算页、订单页、FAQ 或人工客服确认为准。
4. 退换货/质保/质量问题收集订单号、SKU、问题描述、照片/视频、收货时间、包装状态、是否安装或使用。
5. 不直接承诺退款、补发、赔偿、质保结论或固定处理时效。',
    'HELP',
    '帮助中心,FAQ,订单,支付,物流,售后,质保',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'Elecbee 帮助中心与售后提示词');

-- 3) Knowledge base
INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT 'Elecbee 官网业务定位',
       'Elecbee 是做什么的？主要卖什么？',
       'Elecbee 官网定位为全系列电气连接器和组件供应商，面向电子工程师、采购人员、维修人员、外贸客户和普通买家。客服回答应围绕连接器、转接头/适配器、线缆组件、射频同轴、开发板、充电器和电子硬件连接方案展开。官网页面包含商品分类、购物车、订单、地址、询价 RFQ、帮助中心等电商能力。',
       'GENERAL', 'official_site', 'Elecbee,电气连接器,组件供应商,连接器,线缆,适配器,RFQ,订单', 'chat', 'chatKnowledge', 10, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Elecbee 官网业务定位');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT 'Elecbee 商品线总览',
       'Elecbee 有哪些产品分类？',
       'Elecbee 商品线可按连接器、转接头/适配器、线缆组件、射频同轴、开发板、充电器和相关电子硬件周边理解。官网首页数据中可见 MSD Connectors、RF Between Series Cable Assemblies 等模块。用户只说“有没有某类产品”时，应优先走商品搜索或商品列表；用户需要选型时，应追问接口、规格、应用场景和数量。',
       'PRODUCT', 'product_catalog', '产品分类,连接器,转接头,适配器,线缆组件,射频同轴,MSD Connectors,RF Cable Assemblies', 'chat', 'chatKnowledge', 20, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Elecbee 商品线总览');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '连接器选型参数',
       '连接器怎么选？买连接器需要提供什么参数？',
       '连接器选型至少确认：接口系列或型号、公母头、针数/芯数、针距、直头/弯头、板端/线端/面板安装、焊接/压接/螺纹/卡扣方式、额定电流电压、尺寸限制、防水或耐温要求、应用设备和使用环境。如果用户只有图片，应引导上传正面、侧面、尺寸参照和设备接口照片。',
       'PRODUCT', 'connector_selection', '连接器,公母头,针数,针距,板端,线端,面板安装,焊接,压接,防水,MSD,D-Sub,DIN', 'chat', 'chatKnowledge', 30, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '连接器选型参数');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '转接头与适配器兼容性',
       '转接头怎么确认能不能用？适配器是否兼容？',
       '转接头/适配器必须同时确认两端接口类型、公母头方向、尺寸、键位或防呆结构、针脚定义、信号类型、电流电压和机械空间。接口名称相同不代表一定兼容，尤其是航空插头、工业连接器、射频转接头和专用设备接口。建议用户提供原接口照片、设备型号、旧配件型号或商品链接。',
       'PRODUCT', 'adapter_compatibility', '转接头,适配器,兼容,公母头,针脚定义,接口方向,航空插头,设备型号,adapter', 'chat', 'chatKnowledge', 40, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '转接头与适配器兼容性');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '线缆组件与定制线缆',
       '可以定制线缆吗？线缆组件需要提供什么？',
       '线缆组件或定制线缆需要收集：两端连接器型号或图片、公母头、线长、线材类型、线规 AWG、芯数、屏蔽要求、颜色、端子定义/线序、数量、应用环境、目标交期和收货国家。非标线束、射频线、工业线缆建议提供图纸、样品照片或 BOM，并转人工客服/询价确认。',
       'PRODUCT', 'custom_cable', '线缆组件,定制线缆,线束,电缆组件,线长,AWG,线序,屏蔽,BOM,图纸,RFQ,cable assemblies', 'chat', 'chatKnowledge', 50, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '线缆组件与定制线缆');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '射频同轴产品选型',
       '射频同轴连接器或射频线怎么选？',
       '射频同轴产品应确认接口系列（如 SMA、SMB、BNC、N 型、TNC、MCX、MMCX 等）、公母头、阻抗（常见 50 欧姆或 75 欧姆）、频率范围、线缆类型、长度、直头/弯头、安装方式、插损和应用设备。射频场景不要只按外观推荐，必须核对阻抗和频率。',
       'PRODUCT', 'rf_selection', '射频,同轴,SMA,BNC,N型,TNC,MCX,MMCX,阻抗,50欧姆,75欧姆,频率,RF,coaxial', 'chat', 'chatKnowledge', 60, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '射频同轴产品选型');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '开发板和充电器选型',
       '开发板、充电器、电源适配器怎么选？',
       '开发板类问题应确认芯片平台、接口、供电方式、通信协议、扩展需求和应用场景。充电器/电源适配器需要确认输入输出电压、电流、功率、接口尺寸或插头类型、极性、快充协议、认证要求和设备原厂参数。替换电源时输出电压必须匹配，电流/功率应满足设备需求。',
       'PRODUCT', 'board_power', '开发板,充电器,电源适配器,电压,电流,功率,插头,极性,快充协议,认证,board,charger,power adapter', 'chat', 'chatKnowledge', 70, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '开发板和充电器选型');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '价格库存与实时数据口径',
       '这个多少钱？有库存吗？什么时候发货？',
       '价格、库存、促销、交期和运费属于实时信息，AI 不应编造具体数值。应引导用户打开商品详情页、购物车或结算页查看当前价格和库存；如需批量采购、长期供货、定制规格或未找到对应商品，应建议提交询价并提供 SKU/型号、数量、收货国家和目标交期，由人工客服确认。',
       'ORDER', 'price_stock', '价格,库存,交期,运费,促销,报价,询价,SKU,RFQ,批量采购,多少钱', 'chat', 'chatKnowledge', 80, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '价格库存与实时数据口径');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '订单与账号隐私处理',
       '如何处理查询订单、邮箱下订单、账号资料等用户私有数据？',
       '订单、账号、邮箱、个人资料、登录状态、支付记录、地址、发票抬头等都属于用户私有数据。AI 客服不能直接编造或展示这些数据。遇到“查询我的订单”“这个邮箱下的所有订单”“订单状态”“订单详情”等问题，应引导用户登录后进入订单中心查看；遇到账号资料、邮箱绑定、个人信息问题，应引导用户登录后进入账号中心查看；无法确认或需要核实时转人工客服。',
       'ORDER', 'privacy', '订单,我的订单,邮箱订单,订单状态,订单详情,账号,邮箱,个人资料,隐私,登录,order,email,account', 'chat', 'chatKnowledge', 90, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '订单与账号隐私处理');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '帮助中心入口与 FAQ 范围',
       '帮助中心在哪里？FAQ 能解决哪些问题？',
       '帮助中心入口：中文 /zh_cn/faqs，英文 /en/faqs。FAQ 覆盖账号注册登录、找回密码、下单流程、支付失败、优惠券、发票、订单修改、订单取消、物流查询、退换货、保修和售后申请。涉及订单、支付、退款、发票抬头和售后结果时，以 FAQ 页面、订单页、结算页或人工客服确认为准。',
       'HELP', 'help_center', '帮助中心,FAQ,常见问题,账号,登录,注册,密码,支付,优惠券,发票,订单取消,/zh_cn/faqs,/en/faqs', 'chat', 'chatKnowledge', 100, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '帮助中心入口与 FAQ 范围');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '支付发票与优惠券',
       '支付失败怎么办？可以开发票吗？优惠券怎么用？',
       '支付问题应确认订单号、支付时间、支付方式和错误提示；不要要求完整银行卡号、CVV 或支付密码。发票、形式发票或采购凭证需收集订单号、公司名称、税号/采购信息、邮箱和用途。优惠券或折扣码需确认优惠码、适用商品、订单金额、有效期、是否已登录和错误提示。最终处理以 FAQ、结算页、订单页或人工客服确认为准。',
       'HELP', 'payment_invoice_coupon', '支付失败,付款,发票,形式发票,采购凭证,优惠券,折扣码,税号,payment,invoice,coupon', 'chat', 'chatKnowledge', 110, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '支付发票与优惠券');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '物流追踪与清关异常',
       '订单怎么查物流？物流不更新怎么办？清关卡住怎么办？',
       '物流和清关问题需要收集订单号、物流单号、收货国家、最后一条物流轨迹和异常提示。国际配送可能受清关、节假日、天气、偏远地区和承运商处理影响。AI 不应承诺固定到达日期或赔付，应建议用户保留物流截图并转人工客服向承运商核实。',
       'SHIPPING', 'shipping_tracking', '物流,订单追踪,运费,发货,配送,清关,物流不更新,延迟,tracking,shipping,customs,carrier', 'chat', 'chatKnowledge', 120, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '物流追踪与清关异常');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT '退换货质保与质量问题',
       '怎么退货换货？产品有质保吗？质量问题怎么处理？',
       '退换货、质保和质量问题需要收集订单号、SKU、申请原因、商品和包装照片、收货时间、是否已使用/焊接/压接/安装、测试方法和故障表现。买错型号、兼容性不符、质量问题、运输损坏、漏发错发对应处理方式不同。AI 不应直接承诺退款金额、补发、赔偿或处理时效，应转人工客服确认。',
       'AFTER_SALES', 'after_sales', '退货,换货,退款,质保,质量问题,错发,漏发,损坏,照片,视频,订单号,return,exchange,warranty,quality', 'chat', 'chatKnowledge', 130, 1, 'admin', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '退换货质保与质量问题');

-- 4) Rules
INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_GREETING_CAPABILITY', '问候与能力介绍', 'GENERAL', 'KEYWORD',
       '你好,您好,hi,hello,你是谁,你能做什么,你可以做什么,介绍一下',
       5, 'ANSWER', '{}',
       '您好，我是 Elecbee AI 客服，可以帮您进行商品搜索、连接器/线缆/射频/电源类产品选型、价格库存引导、订单与物流帮助、FAQ 查询和售后信息收集。涉及订单、账号、支付、地址等隐私数据时，我会引导您登录后查看或转人工客服核实。',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_GREETING_CAPABILITY');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_PRODUCT_SEARCH', '商品搜索', 'PRODUCT', 'KEYWORD',
       '有没有,找一下,帮我找,搜索,查找,型号,SKU,连接器,转接头,适配器,线缆,电缆,射频,同轴,开发板,充电器,connector,adapter,cable,charger',
       10, 'PRODUCT_SEARCH', '{}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_PRODUCT_SEARCH');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_PRODUCT_LIST', '商品列表查询', 'PRODUCT', 'KEYWORD',
       '有哪些产品,有什么产品,哪些产品,产品列表,商品列表,都有哪些产品,新品,最新产品,what products,which products,product list',
       11, 'LIST', '{"sort":"product_id:desc"}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_PRODUCT_LIST');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_PRICE_QUERY', '价格查询', 'ORDER', 'KEYWORD',
       '价格,多少钱,报价,价格最低,最低价,最便宜,价格最高,最高价,最贵,price,quote,how much,cheapest,lowest price,highest price',
       12, 'PRICE_QUERY', '{}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_PRICE_QUERY');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_BEST_SELLING', '热销销量排行', 'PRODUCT', 'KEYWORD',
       '销量最好,销量最高,销量高,卖得最好,最畅销,热销,热门产品,best selling,top selling,hot selling',
       13, 'LIST', '{"sort":"sales:desc"}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_BEST_SELLING');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_RECOMMEND', '推荐热门内容', 'PRODUCT', 'KEYWORD',
       '推荐,热门推荐,猜你喜欢,爆款,给我推荐,recommend,popular,recommendation',
       14, 'RECOMMEND', '{}', '', '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_RECOMMEND');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_HELP_FAQ', '帮助中心 FAQ', 'HELP', 'KEYWORD',
       '帮助中心,FAQ,常见问题,怎么下单,支付失败,优惠券,发票,取消订单,修改订单,修改地址,退货,换货,退款,保修,物流,help,faqs',
       15, 'FAQ_HELP', '{}',
       '这类问题可以先查看帮助中心。中文入口：/zh_cn/faqs；英文入口：/en/faqs。涉及订单、支付、发票、退款或售后结果时，以 FAQ、订单页、结算页或人工客服确认为准。',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_HELP_FAQ');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_ORDER_CENTER_REDIRECT', '订单中心跳转确认', 'ORDER', 'KEYWORD',
       '我的订单,查询订单,订单状态,订单详情,订单记录,这个邮箱下的订单,所有订单,订单历史,track my order,order status,order detail,my orders',
       6, 'ASK_REDIRECT', '{"redirectUrl":"/zh_cn/user/orders"}',
       '订单信息涉及账号隐私，请先登录账号，在“我的订单”页面查看详情。是否需要为您打开订单中心？',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_ORDER_CENTER_REDIRECT');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_ACCOUNT_CENTER_REDIRECT', '账号中心跳转确认', 'HELP', 'KEYWORD',
       '账号资料,我的账号,邮箱绑定,修改邮箱,个人信息,登录状态,账户信息,account,profile,email binding,my account',
       7, 'ASK_REDIRECT', '{"redirectUrl":"/zh_cn/user/account"}',
       '账号信息涉及隐私，请先登录后在账号中心查看。是否需要为您打开账号中心？',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_ACCOUNT_CENTER_REDIRECT');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_CART_REDIRECT', '购物车跳转确认', 'ORDER', 'KEYWORD',
       '购物车,查看购物车,我的购物车,结算,去结算,cart,checkout',
       16, 'ASK_REDIRECT', '{"redirectUrl":"/zh_cn/cart"}',
       '可以先在购物车中确认商品、数量、价格、运费和可用优惠。是否需要为您打开购物车？',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_CART_REDIRECT');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_RFQ_HANDOFF', '批量采购与询价转人工', 'ORDER', 'KEYWORD',
       '批量采购,批发,询价,报价单,形式发票,BOM,长期供货,定制,非标,RFQ,bulk order,quotation,proforma invoice',
       17, 'HANDOFF', '{}',
       '批量采购、BOM、定制或非标需求需要人工客服进一步确认。请提供商品链接或 SKU、型号规格、目标数量、收货国家/地区、期望交期和特殊要求，我会协助转人工客服处理。',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_RFQ_HANDOFF');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_AFTER_SALES_HANDOFF', '售后问题转人工', 'AFTER_SALES', 'KEYWORD',
       '质量问题,坏了,不能用,损坏,错发,漏发,少件,退货,换货,退款,质保,保修,投诉,damaged,wrong item,missing item,refund,warranty',
       18, 'HANDOFF', '{}',
       '这个问题需要人工客服核实。请提供订单号、商品 SKU、问题描述、清晰照片或视频、包装照片、收货时间以及是否已安装或使用，我会协助转人工客服处理。',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_AFTER_SALES_HANDOFF');

INSERT INTO chat_rule (rule_code, rule_name, category, match_type, match_pattern, priority, action_type, action_config, answer_template, status, created_at, updated_at)
SELECT 'RULE_ELECBEE_SHIPPING_HELP', '物流配送帮助', 'SHIPPING', 'KEYWORD',
       '物流,发货,配送,运费,清关,物流不更新,包裹丢失,运输延迟,tracking,shipping,delivery,customs,carrier,delay',
       19, 'FAQ_HELP', '{}',
       '物流问题请提供订单号、物流单号、收货国家和当前物流轨迹。国际配送可能受清关、节假日、天气、偏远地区和承运商处理影响；具体状态以订单页、承运商轨迹或人工客服确认为准。',
       '1', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_rule WHERE rule_code = 'RULE_ELECBEE_SHIPPING_HELP');
