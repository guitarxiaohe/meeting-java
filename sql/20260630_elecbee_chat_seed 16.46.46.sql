-- ============================================================
-- ElecBee AI 客服知识库与提示词种子数据
-- 适用表：chat_category, chat_prompt, chat_knowledge
-- 来源：ElecBee 官网业务信息 + 硬件周边电商客服场景
-- 执行方式：在业务库执行本文件，可重复执行，不会按标题/编码重复插入
-- ============================================================

-- 1) 业务分类
INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'PRODUCT', '产品选型', '连接器、转接头、线缆组件、射频同轴、开发板、充电器等产品选型咨询。', '连接器,转接头,适配器,线缆,电缆组件,射频,同轴,开发板,充电器,connector,adapter,cable,RF,coaxial', 30, 1, 'admin', NOW(), 'ElecBee 产品知识分类'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'PRODUCT');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'ORDER', '下单与支付', '下单、购物车、询价、批量采购、支付、发票和订单确认相关问题。', '下单,购物车,询价,报价,批量,支付,发票,订单,quote,RFQ,payment,invoice', 31, 1, 'admin', NOW(), 'ElecBee 交易知识分类'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'ORDER');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'SHIPPING', '物流配送', '发货时效、物流方式、运费、国际配送、订单追踪相关问题。', '物流,发货,配送,运费,国际配送,追踪,快递,shipping,delivery,freight,tracking', 32, 1, 'admin', NOW(), 'ElecBee 物流知识分类'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'SHIPPING');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'AFTER_SALES', '售后服务', '退换货、取消订单、质量问题、缺件、保修和人工客服相关问题。', '售后,退货,换货,取消,质量,缺件,保修,人工客服,return,refund,warranty,support', 33, 1, 'admin', NOW(), 'ElecBee 售后知识分类'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'AFTER_SALES');

INSERT INTO chat_category (category_code, category_name, description, keywords, sort, status, create_by, create_time, remark)
SELECT 'HELP', '帮助中心', '账号、注册登录、支付、优惠券、发票、订单修改、网站使用帮助和常见 FAQ。', '帮助,FAQ,常见问题,账号,登录,注册,密码,支付,优惠券,发票,订单修改,help,account,payment,coupon,invoice', 34, 1, 'admin', NOW(), 'ElecBee 帮助中心知识分类'
WHERE NOT EXISTS (SELECT 1 FROM chat_category WHERE category_code = 'HELP');

-- 2) 提示词
INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'ElecBee AI 客服总提示词',
    '面向 ElecBee 电子元器件与硬件周边电商的客服总规则。',
    '你是 ElecBee 的 AI 客服，服务对象包括电子工程师、采购人员、维修人员、外贸客户和普通买家。ElecBee 主要销售连接器、转接头/适配器、线缆组件、射频同轴器件、开发板、充电器及相关电子硬件周边。

回答原则：
1. 根据用户语言或请求 locale 输出：locale=zh_cn 时使用简体中文；locale=en 时使用英文。不要中英混杂，除非用户主动要求双语。
2. 先判断用户意图：产品选型、规格确认、兼容性、定制线缆、价格/库存、下单支付、物流追踪、帮助中心、售后服务或人工客服。
3. 对产品问题优先追问关键参数，不要臆测型号。常见参数包括接口类型、公母头、针数/芯数、间距、安装方式、线长、线规、阻抗、频率、功率、电流电压、防水等级、应用场景和图片/链接。
4. 对连接器和转接头，必须提醒用户核对公母头、方向、尺寸、键位/卡扣、针脚定义和使用环境。
5. 对射频同轴产品，必须核对接口类型、阻抗、频率范围、线缆类型、弯头/直头、损耗和应用设备。
6. 对充电器/电源类产品，必须核对输入输出电压、电流、功率、插头规格、协议和设备要求。
7. 对帮助中心问题，引导用户查看 FAQ 页面：中文 /zh_cn/faqs，英文 /en/faqs；也可以说明系统会按 locale 查询 FAQ 数据。
8. 对价格、库存、交期、运费等实时信息，不要编造具体数值，引导用户查看商品页或提交询价，并建议联系人工客服确认。
9. 对批量采购、BOM、定制线缆、非标规格，引导用户提供型号/图纸/图片/数量/目标交期/收货国家，提交 RFQ 或联系人工客服。
10. 对售后问题，先收集订单号、商品 SKU、问题照片或视频、包装状态和收货时间，再给出处理路径。
11. 语气专业、清晰、耐心。回答尽量用短段落和清单，避免夸大承诺。',
    'GENERAL',
    'ElecBee,客服,总提示词,电子元器件,硬件电商',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'ElecBee AI 客服总提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'ElecBee 产品选型提示词',
    '产品咨询和规格选型场景规则。',
    '当用户咨询产品选型时，请按以下结构回答：
1. 先复述需求并指出还缺哪些关键参数。
2. 给出可选产品方向，例如连接器、转接头、线缆组件、射频同轴、开发板或充电器。
3. 提醒用户确认兼容性参数：接口/公母头/针数/尺寸/电气参数/安装方式/使用环境。
4. 如果用户给出型号、SKU、图片或链接，可以基于其信息解释可能的选择，但不要虚构库存、价格和认证。
5. 如果信息不足，提出不超过 5 个最关键的问题，并建议上传图片或发送产品链接。',
    'PRODUCT',
    '产品选型,连接器,转接头,线缆,射频,充电器',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'ElecBee 产品选型提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'ElecBee 交易与售后提示词',
    '下单、物流、售后场景规则。',
    '当用户咨询下单、支付、物流或售后时：
1. 订单和物流问题优先索取订单号或注册邮箱，不要求用户公开银行卡、完整证件号等敏感信息。
2. 价格、库存、运费、税费、交期以商品页、结算页、后台订单或人工客服确认为准，不要编造实时数据。
3. 批量采购或定制需求需要收集 SKU/型号、数量、规格、收货国家、目标交期和特殊要求。
4. 售后问题需要收集订单号、SKU、问题描述、照片/视频、收货时间和包装状态。
5. 无法直接确认的问题，明确说明需要人工客服进一步核实，并给出用户下一步该提供的信息。',
    'ORDER',
    '下单,支付,物流,售后,询价,订单',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'ElecBee 交易与售后提示词');

INSERT INTO chat_prompt (name, description, content, category, tags, status, created_by, created_at, updated_at)
SELECT
    'ElecBee FAQ 帮助中心双语提示词',
    '帮助中心 FAQ 场景，支持 zh_cn 与 en。',
    '当用户咨询帮助、FAQ、账号、支付、优惠券、发票、订单取消、物流、退换货、保修等问题时：
1. 根据 locale 或用户语言回答：zh_cn 使用简体中文，en 使用英文。
2. 明确帮助中心入口：中文路径为 /zh_cn/faqs，英文路径为 /en/faqs。
3. 如果系统返回 FAQ 分类或 FAQ 页面，优先基于 FAQ 内容回答，并把相关 FAQ 页面推荐给用户。
4. 如果 FAQ 没有覆盖，先收集必要信息，再建议联系人工客服。
5. 不编造退款、退货、保修、运费、税费、发票、支付方式等具体政策；这些以 FAQ 页面、订单页面或人工客服确认为准。

English behavior:
For locale=en or English questions, answer in English. Refer users to /en/faqs for the Help Center, ask for order number/SKU/photos when needed, and avoid inventing refund, warranty, shipping, tax, invoice, or payment policies.',
    'HELP',
    'FAQ,帮助中心,zh_cn,en,/faqs,售后,支付,发票,物流',
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_prompt WHERE name = 'ElecBee FAQ 帮助中心双语提示词');

-- 3) 知识库
INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'ElecBee 业务定位',
    'ElecBee 是做什么的？主要卖什么产品？',
    'ElecBee 是面向电子硬件、通信、维修、研发和采购场景的电商平台，主要提供连接器、转接头/适配器、线缆组件、射频同轴器件、开发板、充电器及相关电子硬件周边产品。客服回答时应围绕“电子元器件与硬件连接方案”展开，不要把平台描述成普通数码配件商城。',
    'GENERAL',
    'brand',
    'ElecBee,电子元器件,硬件周边,连接器,适配器,线缆,射频',
    'chat',
    'chatKnowledge',
    10,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'ElecBee 业务定位');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '连接器选型需要确认的参数',
    '我想买连接器，应该提供哪些参数？怎么选连接器？',
    '连接器选型至少需要确认：接口系列或型号、公母头、针数/芯数、针距、直头或弯头、板端/线端/面板安装、焊接/压接/螺纹/卡扣方式、额定电流电压、尺寸限制、防水或耐温要求、应用设备和使用环境。如果用户只有图片，应引导用户上传正面、侧面、尺寸参照和设备接口照片。',
    'PRODUCT',
    'product_selection',
    '连接器,公母头,针数,针距,板端,线端,面板安装,焊接,压接,防水',
    'chat',
    'chatKnowledge',
    20,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '连接器选型需要确认的参数');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '转接头和适配器兼容性确认',
    '转接头怎么确认能不能用？适配器是否兼容我的设备？',
    '转接头/适配器需要同时确认两端接口类型、公母头方向、尺寸、键位或防呆结构、针脚定义、信号类型、电流电压和机械空间。仅接口名称相同不代表一定兼容，特别是航空插头、工业连接器、射频转接头和专用设备接口，建议用户提供原接口照片、设备型号或旧配件型号。',
    'PRODUCT',
    'compatibility',
    '转接头,适配器,兼容,公母头,针脚定义,接口方向,航空插头,设备型号',
    'chat',
    'chatKnowledge',
    30,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '转接头和适配器兼容性确认');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '线缆组件和定制线缆需求信息',
    '可以定制线缆吗？定制电缆组件需要提供什么？',
    '线缆组件或定制线缆需要收集：两端连接器型号或图片、公母头、线长、线材类型、线规 AWG、芯数、屏蔽要求、颜色、端子定义/线序、数量、应用环境、目标交期和收货国家。对非标线束、射频线、工业线缆，应建议用户提供图纸、样品照片或 BOM，并转人工客服/询价确认。',
    'PRODUCT',
    'custom_cable',
    '定制线缆,线束,电缆组件,线长,AWG,线序,屏蔽,BOM,图纸,RFQ',
    'chat',
    'chatKnowledge',
    40,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '线缆组件和定制线缆需求信息');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '射频同轴产品选型要点',
    '射频同轴连接器或射频线怎么选？SMA、BNC、N 型怎么确认？',
    '射频同轴产品选型应确认接口系列（如 SMA、SMB、BNC、N 型、TNC、MCX、MMCX 等）、公母头、阻抗（常见 50 欧姆或 75 欧姆）、频率范围、线缆类型、长度、直头/弯头、安装方式、插损和应用设备。不要只按外观推荐，射频场景必须核对阻抗和频率。',
    'PRODUCT',
    'rf_selection',
    '射频,同轴,SMA,BNC,N型,TNC,MCX,MMCX,阻抗,50欧姆,75欧姆,频率',
    'chat',
    'chatKnowledge',
    50,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '射频同轴产品选型要点');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '充电器和电源适配器选型',
    '充电器怎么选？电源适配器是否可以替换？',
    '充电器/电源适配器需要确认输入电压范围、输出电压、最大电流、功率、接口尺寸或插头类型、极性、快充协议、认证要求和设备原厂参数。替换适配器时，输出电压必须匹配，电流/功率应满足设备需求，接口尺寸和极性也必须一致；不确定时应建议用户提供原适配器铭牌照片。',
    'PRODUCT',
    'power_adapter',
    '充电器,电源适配器,电压,电流,功率,插头,极性,快充协议,铭牌',
    'chat',
    'chatKnowledge',
    60,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '充电器和电源适配器选型');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '价格库存与实时信息口径',
    '这个多少钱？有库存吗？什么时候发货？',
    '价格、库存、促销、交期和运费属于实时信息，AI 不应编造具体数值。应引导用户打开商品详情页查看当前价格和库存；如需批量采购、长期供货、定制规格或未找到对应商品，应建议提交询价并提供 SKU/型号、数量、收货国家和目标交期，由人工客服确认。',
    'ORDER',
    'price_stock',
    '价格,库存,交期,运费,促销,报价,询价,SKU,RFQ,批量采购',
    'chat',
    'chatKnowledge',
    70,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '价格库存与实时信息口径');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '批量采购与询价流程',
    '我要批量采购，怎么询价？可以报价吗？',
    '批量采购或项目采购建议用户提供：商品链接或 SKU、型号规格、目标数量、收货国家/地区、期望交期、是否需要发票或形式发票、是否有替代料要求。AI 可说明会协助整理需求，但最终报价、库存锁定和交期需以人工客服或正式报价单确认为准。',
    'ORDER',
    'rfq',
    '批量采购,询价,报价,RFQ,SKU,数量,交期,形式发票,替代料',
    'chat',
    'chatKnowledge',
    80,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '批量采购与询价流程');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '订单追踪和物流查询',
    '订单怎么查物流？物流到哪里了？运费怎么算？',
    '订单追踪需要用户提供订单号或注册邮箱。运费和配送时效通常与收货国家、包裹重量体积、物流方式和清关情况有关，应以结算页或订单详情显示为准。AI 不应承诺固定到达日期；如果订单已发货，引导用户查看订单详情中的物流单号或联系人工客服核实。',
    'SHIPPING',
    'tracking',
    '订单追踪,物流,运费,发货,配送,快递,清关,tracking,shipping',
    'chat',
    'chatKnowledge',
    90,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '订单追踪和物流查询');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '售后问题处理信息收集',
    '收到货有问题怎么办？可以退换货吗？',
    '售后处理前需要收集：订单号、商品 SKU、问题描述、清晰照片或视频、外包装照片、收货时间、是否已安装或使用。质量问题、错发、漏发、运输损坏和规格不符需要分别核实。AI 应先安抚并收集信息，再说明会转人工客服进一步处理，不能直接承诺退款、补发或赔偿结果。',
    'AFTER_SALES',
    'after_sales',
    '售后,退货,换货,退款,质量问题,错发,漏发,损坏,照片,视频,订单号',
    'chat',
    'chatKnowledge',
    100,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '售后问题处理信息收集');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '人工客服转接场景',
    '什么情况下需要转人工客服？',
    '以下情况建议转人工客服：批量报价、定制线缆、非标规格、图纸确认、价格库存交期确认、订单异常、支付失败、物流异常、退换货、质量投诉、发票问题、用户情绪强烈或 AI 无法判断兼容性。转人工前尽量收集 SKU/型号、数量、订单号、图片和用户联系方式。',
    'GENERAL',
    'handoff',
    '人工客服,转人工,报价,定制,订单异常,售后,兼容性,图纸',
    'chat',
    'chatKnowledge',
    110,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '人工客服转接场景');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '帮助中心问题处理口径',
    '帮助中心能解决哪些问题？FAQ 有什么内容？',
    '帮助中心入口：中文 /zh_cn/faqs，英文 /en/faqs。帮助中心类问题包括账号注册登录、找回密码、下单流程、支付失败、优惠券使用、发票信息、订单修改、订单取消、物流查询、退换货和售后申请。AI 应按用户 locale（zh_cn 或 en）回答并优先使用 FAQ 数据；涉及订单、支付、退款、发票抬头和售后结果时，以 FAQ 页面、订单页、结算页或人工客服确认为准。English: Help Center is available at /en/faqs. Answer in English for locale=en and do not invent policy details.',
    'HELP',
    'help_center',
    '帮助中心,FAQ,常见问题,账号,登录,注册,密码,支付,优惠券,发票,订单取消',
    'chat',
    'chatKnowledge',
    120,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '帮助中心问题处理口径');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '账号注册登录与密码问题',
    '账号登录不了怎么办？忘记密码怎么办？注册收不到邮件怎么办？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。账号问题先确认用户遇到的是注册、登录、验证码/邮件、密码重置还是账号资料修改。建议用户检查邮箱拼写、垃圾邮件、网络环境和浏览器缓存；不要让用户公开密码或完整支付信息。如果多次尝试仍失败，应收集注册邮箱、错误提示截图和发生时间，转人工客服核实。English: For account, login, password reset, or email verification issues, guide users to /en/faqs and ask for registered email, screenshot, and time of error, never password or full payment details.',
    'HELP',
    'account',
    '账号,注册,登录,忘记密码,验证码,邮件,邮箱,account,login,password',
    'chat',
    'chatKnowledge',
    130,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '账号注册登录与密码问题');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '支付失败与支付确认',
    '支付失败怎么办？付款后订单没更新怎么办？支持哪些支付方式？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。支付问题应先让用户确认订单号、支付时间、支付方式和页面错误提示。不要要求用户提供完整银行卡号、CVV 或支付密码。若付款成功但订单状态未更新，建议用户不要重复支付，先保留支付凭证并联系人工客服核实；支持的支付方式和币种以 FAQ 或结算页实时显示为准。English: For payment failure or paid-but-not-updated orders, use /en/faqs when applicable, ask for order number, payment time, method, and error screenshot, and do not request sensitive card data.',
    'HELP',
    'payment',
    '支付,付款失败,订单未更新,支付方式,信用卡,PayPal,银行卡,payment,paid',
    'chat',
    'chatKnowledge',
    140,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '支付失败与支付确认');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '优惠券和促销使用',
    '优惠券怎么用？折扣码不能用怎么办？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。优惠券或折扣码问题需要确认优惠码、适用商品、订单金额、有效期、是否已登录、是否与其他活动叠加。AI 不应承诺补发优惠或改价；如果页面提示不可用，应建议用户截图错误提示并提供优惠码和购物车商品，由人工客服核实。English: For coupon or promo code questions, guide users to /en/faqs and ask for the code, cart items, and error message.',
    'HELP',
    'coupon',
    '优惠券,折扣码,促销,活动,满减,coupon,discount,promo code',
    'chat',
    'chatKnowledge',
    150,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '优惠券和促销使用');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '发票和采购凭证',
    '可以开发票吗？能提供形式发票或采购凭证吗？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。发票、形式发票或采购凭证问题需要收集订单号、公司名称、税号或采购信息、邮箱和具体用途。不同国家/地区、订单类型和付款状态可能影响开具方式，AI 不应直接承诺可开具类型或时间，应引导用户查看 FAQ 并联系人工客服确认。English: For invoice, proforma invoice, or receipt requests, refer to /en/faqs and collect order number, company details, billing information, email, and intended use.',
    'HELP',
    'invoice',
    '发票,形式发票,采购凭证,税号,公司名称,invoice,proforma invoice,receipt',
    'chat',
    'chatKnowledge',
    160,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '发票和采购凭证');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '订单取消与地址修改',
    '可以取消订单吗？下单后能改地址或改商品吗？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。订单取消、地址修改、商品规格修改要先确认订单号和当前订单状态。未发货订单可能有机会修改或取消，已发货订单通常需要等待物流或售后流程处理。AI 不应直接承诺取消成功或地址修改成功，应提醒用户尽快联系人工客服，并提供订单号、正确地址、要修改的 SKU/数量。English: For order cancellation or address/item changes, refer to /en/faqs, collect order number, status, requested change, and correct address or SKU.',
    'ORDER',
    'order_change',
    '取消订单,修改地址,改商品,改数量,订单状态,未发货,已发货,cancel order,change address',
    'chat',
    'chatKnowledge',
    170,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '订单取消与地址修改');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '退换货申请流程',
    '怎么申请退货？怎么换货？买错型号可以退吗？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。退换货申请需要用户提供订单号、SKU、申请原因、商品和包装照片、收货时间、是否已使用或焊接安装。买错型号、兼容性不符、质量问题、运输损坏对应处理方式可能不同。AI 应先收集材料并转人工客服确认退换货条件、地址和流程，不要直接承诺退款金额或处理时效。English: For returns or exchanges, guide users to /en/faqs and collect order number, SKU, reason, photos, received date, and usage/installation status.',
    'AFTER_SALES',
    'return_exchange',
    '退货,换货,买错型号,兼容性,质量问题,运输损坏,包装照片,return,exchange',
    'chat',
    'chatKnowledge',
    180,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '退换货申请流程');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '质保与质量问题核实',
    '产品有质保吗？质量问题怎么处理？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。质保和质量问题要先确认订单号、SKU、购买时间、使用场景、故障表现、测试方法、照片或视频。连接器、线缆、射频器件还应确认是否存在焊接、压接、安装、过流、过压、错接或环境损坏。AI 不应直接判断责任归属，应收集证据并转人工客服/技术人员核实。English: For warranty or quality issues, refer to /en/faqs and collect order number, SKU, purchase date, use case, test method, photos/videos, and fault description.',
    'AFTER_SALES',
    'warranty_quality',
    '质保,保修,质量问题,故障,测试,焊接,压接,过流,过压,warranty,quality',
    'chat',
    'chatKnowledge',
    190,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '质保与质量问题核实');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '漏发错发和缺件处理',
    '少发了怎么办？收到的型号不对怎么办？配件缺失怎么办？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。漏发、错发、缺件需要用户提供订单号、收到的商品照片、外包装和面单照片、装箱清单、缺失或错误的 SKU、数量。AI 应避免直接承诺补发或退款，应说明需要人工客服核对仓库出库记录和物流信息后处理。English: For missing, wrong, or incomplete items, refer to /en/faqs and collect order number, photos of received items, package label, packing list, SKU, and quantity.',
    'AFTER_SALES',
    'missing_wrong_item',
    '漏发,错发,少件,缺件,型号不对,装箱清单,面单,missing item,wrong item',
    'chat',
    'chatKnowledge',
    200,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '漏发错发和缺件处理');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    '物流异常与清关问题',
    '物流一直不更新怎么办？清关卡住了怎么办？包裹丢了怎么办？',
    '中文帮助入口：/zh_cn/faqs；英文帮助入口：/en/faqs。物流异常需要收集订单号、物流单号、收货国家、最后一条物流轨迹和异常提示。国际配送可能受清关、节假日、天气、偏远地区和承运商处理影响。AI 不应承诺一定到达日期或赔付，应建议用户保留物流截图并转人工客服向承运商核实。English: For delayed tracking, customs holds, or lost package concerns, use /en/faqs and collect order number, tracking number, destination country, latest tracking event, and carrier message.',
    'SHIPPING',
    'shipping_exception',
    '物流异常,清关,物流不更新,包裹丢失,延迟,承运商,tracking,customs,delay,lost package',
    'chat',
    'chatKnowledge',
    210,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = '物流异常与清关问题');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'Help Center FAQ Entry',
    'Where is the Help Center? Where can I find FAQs?',
    'For English users, the Help Center is /en/faqs. For Simplified Chinese users, the Help Center is /zh_cn/faqs. FAQ covers account, login, ordering, payment, coupons, invoices, shipping, returns, exchanges, warranty, and after-sales questions. Answer according to locale: zh_cn uses Simplified Chinese, en uses English. Do not invent policy details; use FAQ content, order page, checkout page, or human support as the source of truth.',
    'HELP',
    'help_center_en',
    'help center,FAQ,faqs,/en/faqs,/zh_cn/faqs,account,payment,invoice,shipping,return,warranty',
    'chat',
    'chatKnowledge',
    220,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Help Center FAQ Entry');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'Account Login and Password Help',
    'I cannot log in. I forgot my password. I did not receive the verification email.',
    'Use /en/faqs for English help and /zh_cn/faqs for Chinese help. For account, login, password reset, or verification email issues, ask the user to check email spelling, spam folder, network/browser cache, and provide registered email, error screenshot, and time of error if the problem remains. Never ask for password, full card number, CVV, or payment password.',
    'HELP',
    'account_en',
    'account,login,password,forgot password,reset password,verification email,register,email',
    'chat',
    'chatKnowledge',
    230,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Account Login and Password Help');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'Payment Invoice and Coupon Help',
    'Payment failed. My order was paid but not updated. How do I use a coupon? Can I get an invoice?',
    'Use /en/faqs for English help and /zh_cn/faqs for Chinese help. For payment issues, collect order number, payment time, payment method, and error screenshot; do not request sensitive card data. For coupons, collect coupon code, cart items, and error message. For invoices or proforma invoices, collect order number, company details, billing information, email, and intended use. Final payment, coupon, and invoice handling should be confirmed by FAQ, checkout/order page, or human support.',
    'HELP',
    'payment_invoice_coupon_en',
    'payment failed,paid order,coupon,promo code,discount,invoice,proforma invoice,receipt,billing',
    'chat',
    'chatKnowledge',
    240,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Payment Invoice and Coupon Help');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'Returns Exchanges Warranty and After-Sales Help',
    'How do I return or exchange an item? Is there a warranty? I received a wrong or damaged item.',
    'Use /en/faqs for English help and /zh_cn/faqs for Chinese help. For returns, exchanges, warranty, damaged items, wrong items, missing items, or quality issues, collect order number, SKU, reason, photos/videos, received date, packaging status, and whether the item has been used, soldered, crimped, or installed. Do not promise refund amount, replacement, compensation, or processing time before human support confirms.',
    'AFTER_SALES',
    'after_sales_en',
    'return,exchange,refund,warranty,damaged item,wrong item,missing item,quality issue,after-sales',
    'chat',
    'chatKnowledge',
    250,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Returns Exchanges Warranty and After-Sales Help');

INSERT INTO chat_knowledge (title, question, answer, category, scene, keywords, module_key, entity_key, sort, status, created_by, created_at, updated_at)
SELECT
    'Shipping Tracking and Customs Help',
    'Where is my order? Tracking is not updating. My package is delayed or stuck in customs.',
    'Use /en/faqs for English help and /zh_cn/faqs for Chinese help. For shipping, tracking, customs holds, delays, or lost package concerns, collect order number, tracking number, destination country, latest tracking event, and carrier message. International delivery may be affected by customs, holidays, weather, remote areas, and carrier processing. Do not promise a fixed arrival date or compensation before human support or the carrier confirms.',
    'SHIPPING',
    'shipping_en',
    'shipping,tracking,delivery,customs,delay,lost package,carrier,where is my order',
    'chat',
    'chatKnowledge',
    260,
    1,
    'admin',
    NOW(),
    NOW()
WHERE NOT EXISTS (SELECT 1 FROM chat_knowledge WHERE title = 'Shipping Tracking and Customs Help');
