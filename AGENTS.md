# AGENTS.md — xiaohe 后端仓库

本文供 **AI 编码助手** 快速理解项目结构与约定。具体的编码规范、API 协议、工具类用法见 `.skills/SKILL.md`；通用编码纪律见 `.skills/code-expert/SKILL.md`。

## 项目是什么

- **基座：** Spring Boot 多模块 Maven 项目，包统一 `com.xiaohe`
- **定位：** 配置化快速开发后台（扩展自 RuoYi），支持通过 `entity_config` + `field_config` 动态生成 CRUD API
- **JDK：** Java 17（开发实际使用），编码 UTF-8
- **关联项目：**
  - `xiaoheDOM/` — 前端（Vue 3 + TypeScript + Vite + Pinia + Element Plus），独立 Git 仓库
  - `xiaohe-worker/` — 会议 RTC Worker（Python FastAPI + LiveKit + Fun-ASR），本仓库内
  - `wx/` — 微信小程序，独立仓库

## 模块速览

| 模块 | 职责 |
|------|------|
| **xiaohe-admin** | Web 入口（`XiaoHeApplication`），Controller 层，配置与应用 yml，部分 Mapper XML |
| **xiaohe-framework** | 安全、数据源、全局异常、MyBatis 装配（含 `@MapperScan(“com.xiaohe.**.mapper”)`） |
| **xiaohe-system** | 核心业务域：用户/菜单/角色/字典、FieldConfig、EntityConfig、动态实体查询、通用 Mapper/Service |
| **xiaohe-cms** | 内容管理 + **会议模块**：博客、评论、标签、分类、消息、图表、文件；会议生命周期（创建/加入/结束/互动）、LiveKit RTC Token、Fun-ASR 流式转写接收、同说话人合并、AI 总结、屏幕共享控制 |
| **xiaohe-common** | 通用工具：`AjaxResult`、`BaseController`、分页、`PageHelper`、`StringUtils` |
| **xiaohe-quartz** | 定时任务管理 |
| **xiaohe-generator** | 代码生成器 |
| **xiaohe-worker** | **Python 服务**（FastAPI）：LiveKit 房间连接、Fun-ASR 实时 WebSocket 转写、参会人音频流处理、VAD 语音检测、转写结果上报 Java 后端 |

**依赖方向：** `admin → framework + system + cms + quartz + generator`，`common` 不得引用业务模块。`xiaohe-worker` 独立进程，通过 HTTP API 与 Java 后端通信。

## 会议模块架构

```
浏览器 (LiveKit SDK) ──RTC──> LiveKit Server <──RTC── Python Worker (Fun-ASR)
       │                              │                        │
       │ WebSocket                    │ HTTP callback          │ HTTP POST
       ▼                              ▼                        ▼
  Java 后端 (xiaohe-cms)  ◄───────────────────────────────────┘
       会议状态管理 / 转写合并持久化 / 总结生成 / 屏幕共享控制
```

### 会议状态流转
```
ACTIVE → CLOSING → CLOSED_SUCCESS / CLOSE_FAILED
```
- `ACTIVE`：进行中，可加入/转写/共享
- `CLOSING`：主持人点结束，Worker 仍在排空尾帧，依然接受 RTC 数据
- `CLOSED_SUCCESS`：正常关闭完成
- `CLOSE_FAILED`：Worker 回调超时兜底关闭

### 会议关键文件

| 内容 | 路径 |
|------|------|
| 会议 Service | `xiaohe-cms/.../meeting/service/impl/CmsMeetingServiceImpl.java` |
| RTC Service | `xiaohe-cms/.../meeting/service/impl/CmsMeetingRtcServiceImpl.java` |
| 会议 Controller | `xiaohe-cms/.../meeting/controller/CmsMeetingController.java` |
| RTC Controller | `xiaohe-cms/.../meeting/controller/CmsMeetingRtcController.java` |
| Mapper XML | `xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml` |
| Mapper 接口 | `xiaohe-cms/.../meeting/mapper/CmsMeetingMapper.java` |
| 会议表 SQL | `sql/cms_meeting.sql` |
| Worker 入口 | `xiaohe-worker/app/server.py` |
| ASR 客户端 | `xiaohe-worker/app/asr_client.py` |
| 音频流处理 | `xiaohe-worker/app/participant_stream.py` |
| LiveKit 运行器 | `xiaohe-worker/app/livekit_runner.py` |
| Worker 配置 | `xiaohe-worker/app/config.py` |

### 会议 WebSocket 事件类型

| 事件 type | 用途 |
|-----------|------|
| `meeting_state` | 会议状态/参会人列表更新 |
| `meeting_state_changed` | 状态变更（CLOSING/CLOSED） |
| `meeting_transcript` | 已确认转写（final） |
| `meeting_transcript_partial` | 流式转写进行中（partial，不持久化） |
| `meeting_stage_summary` | 阶段总结生成 |
| `meeting_live_summary` | 实时滚动总结 |
| `meeting_final_summary` | 最终纪要 |
| `meeting_closed` | 会议已关闭 |
| `meeting_screen_share_state` | 屏幕共享状态变更 |
| `meeting_interaction` | 互动消息（举手/表情/文字） |

### Worker 配置 (Python)

| 配置项 | 说明 |
|--------|------|
| `dashscope_api_key` | 阿里云百炼 API Key（需 sk- 开头） |
| `fun_asr_model` | Fun-ASR 模型名称 |
| `fun_asr_frame_ms` | PCM 帧大小（毫秒），默认 100ms |
| `fun_asr_sample_rate` | 采样率，默认 16000 |
| `fun_asr_ws_url` | Fun-ASR WebSocket 地址 |
| `worker_internal_token` | Worker 内部令牌（与 Java 端一致） |
| `silence_close_threshold_ms` | 沉默关闭阈值 |

## 关键文件位置

| 内容 | 路径 |
|------|------|
| 系统 Controller | `xiaohe-admin/src/main/java/com/xiaohe/web/controller/system/` |
| 字段配置 Controller | `xiaohe-admin/.../controller/system/FieldConfigController.java` |
| 动态实体 Service | `xiaohe-system/.../service/impl/DynamicEntityDataServiceImpl.java` |
| Mapper XML | `xiaohe-system/src/main/resources/mapper/system/` |
| 数据库初始化 SQL | `sql/field_config_init.sql` |
| 字段元数据表 | `entity_config`（entity_key → table_name）、`field_config`（列配置） |
| 应用配置 | `xiaohe-admin/src/main/resources/application.yml` |
| 全局异常处理 | `xiaohe-framework/.../GlobalExceptionHandler.java` |
| WebSocket 配置 | `xiaohe-framework/.../config/WebSocketConfig.java` |
| WebSocket 鉴权 | `xiaohe-framework/.../websocket/WsAuthInterceptor.java` |
| WebSocket 在线状态 | `xiaohe-framework/.../websocket/NotifyWebSocketHandler.java` |

## 快速 CRUD 开发优先级

新增后台管理类 CRUD 时，优先按下面顺序判断，不要一上来写 Controller/Service/Mapper：

1. **动态实体 CRUD（首选）**：只需要普通增删改查、列表筛选、详情、导入导出、字典显示、关联下拉时，走 `entity_config + field_config + 通用动态实体 API`。
2. **代码生成器 CRUD**：需要标准 Java 分层代码、独立权限点、较多后端业务扩展，但仍是常规表 CRUD 时，先用 `xiaohe-generator` 导入表并生成，再局部改业务逻辑。
3. **手写标准 CRUD**：只有涉及复杂事务、跨表聚合、特殊权限、外部接口编排、非标准返回结构时，才新增标准 Controller/Service/Mapper/XML。
4. **自定义接口 + 动态实体混用**：列表和表单仍尽量走动态实体，特殊按钮或动作单独加业务接口。

### 动态实体最快闭环

适用场景：业务表字段明确，页面就是“列表 + 筛选 + 新增/编辑/复制/删除 + 详情”。

后端步骤：

1. 建业务表，至少包含一个数值主键，推荐保留 `create_by/create_time/update_by/update_time`。
2. 写入 `entity_config`：
   - `entity_key` 是前端访问和模块注册用的唯一键，建议小驼峰，如 `chatRule`。
   - `table_name` 必须等于真实物理表名。
   - 配好实体名称、排序、是否显示等元数据。
3. 写入 `field_config`：
   - `entity_key` 必须对应 `entity_config.entity_key`。
   - `field_key` 使用数据库列名的下划线格式，如 `create_by`、`rule_name`。
   - `field_name` 是前端展示名。
   - `field_type` 决定前端控件：`input/text/select/dict/date/datetime/textarea/number/switch/file/by/user`。
   - `field_role` 用于特殊语义：`createUser`、`updateUser`、`fileInfo`。
   - `dict_code` 用于字典字段，`select_entity_key/select_value_field/select_label_field` 用于关联实体下拉。
   - `is_visible` 控制列表/详情是否展示，`is_fuzzy_search` 控制是否生成筛选。
4. 用通用接口验证：
   - `GET /system/fieldConfig/listByEntityKey/{entityKey}` 无分页参数：返回字段配置。
   - `GET /system/fieldConfig/listByEntityKey/{entityKey}?pageNum=1&pageSize=20`：返回业务数据分页。
   - `POST /system/fieldConfig/data/{entityKey}`：新增。
   - `PUT /system/fieldConfig/data/{entityKey}/{id}`：更新。
   - `DELETE /system/fieldConfig/delete/{entityKey}/{ids}`：批量删除。
5. 前端只需要在 `xiaoheDOM/src/features/entities/<entityKey>/module.ts` 注册 `EntityModule`，多数情况下不用新增 API 文件。

后端交付物优先级：

- **只做配置**：新增表 + `entity_config` + `field_config`，能跑通通用接口即完成后端 CRUD。
- **配置 + 生成器**：表结构已经稳定但需要标准 Java 文件时，在 `/tool/gen` 导入表并保存生成配置；生成器会读取已有 `field_config` 作为知识库，并在保存时同步 `entity_config/field_config`。
- **配置 + 少量接口**：列表/表单仍走动态实体，只有特殊按钮、统计、状态流转、外部接口调用才新增业务接口。
- **全量手写**：只有动态实体和生成器都无法表达复杂业务时才手写完整分层。

动态实体上线检查：

- `entity_config.table_name` 必须指向真实表，`entity_key` 与前端目录名一致。
- `field_config.field_key` 使用数据库列名；前端展示时再做驼峰转换，不要在配置里混用驼峰列名。
- 需要筛选的字段配置 `is_fuzzy_search=1`；需要列表/详情展示的字段配置 `is_visible=1`。
- 字典字段必须配置 `dict_code`；关联下拉必须配置 `select_entity_key/select_value_field/select_label_field`。
- 动态接口权限走 `@ss.hasEntityPermi(#entityKey, 'list/add/edit/remove/query/import/export')`，新增菜单权限时要与 `entityKey` 对齐。
- 调整字段配置或生成器保存后，确认动态实体元数据缓存已刷新；必要时调用相关 Service 的 `evictMetadataCache(entityKey)`。

### 字段配置速查

| 需求 | field_config 配法 |
|------|-------------------|
| 文本输入/模糊筛选 | `field_type=input/text`，`is_fuzzy_search=1` |
| 长文本 | `field_type=textarea` |
| 数字 | `field_type=number` |
| 开关 | `field_type=switch` |
| 日期/时间 | `field_type=date/datetime` |
| 字典下拉 | `field_type=dict` + `dict_code` |
| 关联实体下拉 | `field_type=select` + `select_entity_key` + `select_value_field` + `select_label_field` |
| 文件 | `field_type=file` 或 `field_role=fileInfo` |
| 创建人/更新人展示 | `field_type=by/user` 或 `field_role=createUser/updateUser` |
| 列宽/固定列 | 配 `width`、`fixed` |
| 列排序 | 配 `sort`，前端拖拽后调用 `/system/fieldConfig/sort` |

### 代码生成器使用边界

当动态实体不够用但仍是标准 CRUD 时，用代码生成器：

1. 确认数据库表和字段注释完整。
2. 在前端 `/tool/gen` 导入表，或调用后端 `/tool/gen/importTable?tables=表名`。
3. 生成器会结合 `field_config` 知识库推断字段类型、字典、关联字段和表单控件。
4. 检查并保存 `gen_table/gen_table_column` 配置。
5. 预览代码，确认包名、模块名、权限标识、主键字段。
6. 生成代码后只改业务差异，不要大面积重写模板代码。

生成器与动态实体关系：

- 导入表时，生成器会按 `field_key` 读取已有 `field_config` 知识库，辅助推断字段类型、字典、关联字段和控件。
- 保存生成配置时，会确保存在对应 `entity_config`，并把 `gen_table_column` 同步回 `field_config`。
- 生成器适合沉淀标准 Controller/Service/Mapper，但普通后台 CRUD 的第一验证入口仍是动态实体 API。
- 生成后的 Java 代码只承载确实需要的业务差异；不要因为用了生成器就放弃前端通用 `EntityModule` 页面。

代码生成更适合：

- 需要独立菜单权限和标准 RuoYi 风格接口。
- 需要后端扩展复杂校验、事务或导出逻辑。
- 需要给第三方或其他端提供明确的标准 REST API。

不适合：

- 只是普通后台数据维护页面。
- 只是要多几个列表字段、筛选项、字典展示。
- 可以通过 `field_config` 和前端 `EntityModule` 配置完成的页面。

## 编码约束

1. **最小改动**：只改任务相关文件，不要顺带重构或格式化无关代码
2. **风格一致**：新代码与相邻类保持同一套异常/日志/校验/工具用法
3. **安全**：新接口默认加 `@PreAuthorize`；动态 SQL 必须白名单化标识符（表名/列名）
4. **分页**：列表分页优先用 `startPage()` + `getDataTable()`
5. **新需求优先方案**：能用动态实体 API 解决的，不要写标准 CRUD

## WebSocket / 在线状态约定

- **握手地址：** 统一使用 `/ws/notify`
- **鉴权方式：** 浏览器原生 WebSocket 不走 `Authorization` 头，后端统一从 query 参数 `?token=...` 取 JWT，由 `WsAuthInterceptor` 校验
- **安全链路：** `/ws/notify` 在 Spring Security 中放行，真正的登录校验放在 WebSocket 握手拦截器中完成
- **在线定义：** 当前实现中”在线”指该用户存在活跃 WebSocket 连接，不等同于 Redis 登录态仍然存在
- **实时消息：** 后端通过 `WsMessage` 统一承载通知与在线状态快照；在线状态快照消息类型为 `presence_snapshot`，字段为 `userIds`
- **多实例提醒：** 当前在线状态基于单实例内存 `SESSIONS`，若后端横向扩容，需要改为 Redis 等共享状态，不要默认跨实例准确
- **改动原则：** 新增实时在线能力时，优先复用 `NotifyWebSocketHandler` 与 `WsMessage`，不要额外再开第二条 WebSocket 通道

## 与 AI 协作

- 本文件 + `.skills/SKILL.md` + `.skills/code-expert/SKILL.md` 是 AI 的完整上下文，每次新任务请先阅读
- 新增功能前，先判断是否可以用动态实体（entity_config + field_config）解决
- 后端新增接口时，同步通知前端同学更新对应的 API 模块
- 统一返回结构，不要随意换一套 JSON 结构
- 涉及会议改动时，注意 Java/Python Worker/前端三端的同步协调

> 若本文件与代码不一致，**以代码与 `application.yml` 为准**，并建议更新本文件。
