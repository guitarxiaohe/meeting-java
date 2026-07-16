# Meeting Fun-ASR Realtime Migration Design

## 1. Goal

将当前会议系统的“实时转写”能力从小米 MiMo ASR 迁移为阿里云 `Fun-ASR` 实时识别能力，同时保留以下既有业务能力：

- LiveKit 会议接入能力保持不变
- 前端会议抽屉与会议主视图保持现有交互方向
- Java 后端继续作为会议业务中台
- MiMo 继续负责 AI 实时总结、阶段总结、最终总结
- “每个人的发言仍然落库”的业务要求保持不变

本设计文档只描述方案，不包含代码实现。

## 2. Current State

### 2.1 当前链路

当前会议链路分为四层：

1. 前端 `xiaoheDOM`
2. Python RTC Worker `xiaohe-worker`
3. Java 会议业务服务 `xiaohe-cms`
4. MiMo 模型服务

### 2.2 当前关键文件

- 前端会议抽屉：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- 前端会议 Store：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- LiveKit 房间管理：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/composables/use-livekit-room.ts`
- Python Worker 入口：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/server.py`
- Python 音频处理：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- Python LiveKit 订阅：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/livekit_runner.py`
- Python ASR 客户端：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- Java RTC Controller：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingRtcController.java`
- Java RTC Service：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- Java 会议 Service：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- Meeting Mapper XML：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- 会议配置：
  - `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-admin/src/main/resources/application.yml`

### 2.3 当前转写方式

当前转写并不是真正实时音频流。

当前流程是：

1. Worker 收到 LiveKit 音频帧
2. Worker 在内存中累计一段音频
3. 把整段音频编码为 WAV / Base64
4. 调用 MiMo `chat/completions`
5. MiMo 以 SSE 形式返回 partial / final
6. Worker 再调用 Java `/rtc/transcript`
7. Java 推 WebSocket 给前端

这是一种“分段上传 + 结果流式返回”方案，不是“边采边送帧边回字”的真流式方案。

### 2.4 当前已存在接口

当前 Java 侧已有 RTC 接口如下：

- `POST /cms/meeting/session/{meetingId}/rtc/token`
- `POST /cms/meeting/session/{meetingId}/rtc/start`
- `POST /cms/meeting/session/{meetingId}/rtc/stop`
- `POST /cms/meeting/session/{meetingId}/rtc/chunk`
- `POST /cms/meeting/session/{meetingId}/rtc/transcript`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-started`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-stopped`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-heartbeat`

其中：

- `/rtc/chunk` 是旧音频片段上传链路
- `/rtc/transcript` 是转写结果上报链路

### 2.5 当前主要问题

1. 首字慢
2. 多人同时说话时容易互相拖慢
3. MiMo ASR 链路不是双向流式
4. 旧链路依赖“切片后识别”，天然有等待时间
5. 实时总结和转写的输入节奏不够细
6. 共享屏幕接入后，画面理解和字幕节奏更难对齐

## 3. Target Architecture

### 3.1 目标职责划分

- 前端：只负责展示、控制、状态同步
- Python Worker：负责 LiveKit 音频接入与阿里云 `Fun-ASR` 真流式转写
- Java 后端：负责业务校验、WebSocket 推送、转写落库、总结触发、会议状态管理、共享屏幕互斥控制
- MiMo：负责 AI 总结

### 3.2 目标原则

1. 不让前端直接连接阿里云 ASR
2. 不把阿里云密钥暴露给浏览器
3. 不把实时 ASR 再搬回 Java
4. 不推翻当前 Java 的业务接口设计
5. 优先复用当前 `/rtc/transcript` 结果上报协议
6. 保留“每个人发言落库”的业务语义
7. 后续如果接入共享屏幕抽帧图片理解，再让 MiMo 负责图片理解与多模态总结
8. 会议是否允许重新进入、是否显示悬浮恢复入口，只认数据库会议状态
9. 结束会议采用“先写数据库关闭中，再通过 MQ 异步关闭 LiveKit 和 Worker”的模式

### 3.3 目标拓扑

```mermaid
flowchart LR
    A[Frontend xiaoheDOM] -->|RTC join/meeting control| B[LiveKit]
    B -->|remote audio frames| C[Python Worker]
    C -->|streaming PCM frames| D[Aliyun Fun-ASR]
    D -->|partial/final transcript| C
    C -->|/rtc/transcript| E[Java Meeting Service]
    E -->|WebSocket meeting_*| A
    E -->|summary input| F[MiMo Summary]
    A -->|screen share state| E
    E -->|future image understanding input| F
```

## 4. Scope

### 4.1 本次包含

- 实时转写服务从 MiMo ASR 迁移到 Fun-ASR
- Worker 音频处理模式改为真流式
- Java 继续消费 `partial / final`
- 前端继续通过 WebSocket 接收实时字幕
- 连续发言的数据库落库策略优化
- 实时总结输入改为更稳定的“连续发言流”
- 共享屏幕只保留基础共享能力与界面状态展示，不引入视频理解成本
- 会议关闭状态机改造
- MQ 异步关闭 LiveKit / Worker，并回写最终关闭结果
- 会议入口、悬浮入口、抽屉恢复逻辑全部改为只认数据库状态

### 4.2 本次不包含

- 前端直连阿里云 ASR
- 完整视频通话链路重构
- LiveKit 服务端架构替换
- 会议 UI 全量重设计
- 把总结能力从 MiMo 改为阿里云
- 共享屏幕视频理解
- 共享屏幕抽帧图片理解实现代码

## 5. Frontend Design

### 5.1 前端职责

前端不直接接入阿里云。

前端继续做以下事情：

1. 会议发起、加入、离开
2. LiveKit 房间连接
3. WebSocket 实时消息消费
4. 字幕展示
5. AI 总结展示
6. 参会人状态展示
7. 共享屏幕状态展示

### 5.2 前端不改的部分

以下能力保持现有职责不变：

- `use-livekit-room.ts` 继续处理浏览器端本地麦克风、扬声器、房间连接
- `meeting.ts` 继续作为会议状态主 Store
- `global-meeting-drawer/index.vue` 继续作为会议抽屉核心展示容器
- 前端不关心具体调用 MiMo 还是 Fun-ASR

### 5.3 前端数据输入源

前端会议展示依赖两个通道：

1. HTTP 拉取会议详情
2. WebSocket 增量推送会议事件

实时字幕和实时总结都应继续以 WebSocket 为主，不依赖高频 HTTP 轮询。

### 5.4 前端实时字幕展示规则

实时字幕区目标语义：

1. 同一参会人连续说话时，前端视图中只维护一个连续段
2. 不同参会人说话时再换行
3. `partial` 到达时更新当前说话人的临时字幕
4. `final` 到达时用正式文本替换或追加到当前连续段
5. 超过 20 条连续发言段时自动滚动到底部
6. 不显示滚动条，不允许用户手动滚动

### 5.5 前端消息处理规范

前端需要继续消费以下消息：

- `meeting_transcript_partial`
- `meeting_transcript`
- `meeting_live_summary`
- `meeting_stage_summary`
- `meeting_final_summary`
- `meeting_closed`
- `meeting_interaction`

建议语义：

| 消息类型 | 用途 | 是否持久化到前端主数据 |
|---|---|---|
| `meeting_transcript_partial` | 实时临时字幕 | 否，只维护临时状态 |
| `meeting_transcript` | 正式确认字幕 | 是，进入正式 transcript 列表 |
| `meeting_live_summary` | AI 实时总结 | 是，覆盖当前实时总结文本 |
| `meeting_stage_summary` | 阶段总结 | 是 |
| `meeting_final_summary` | 最终总结 | 是 |
| `meeting_closed` | 会议已关闭 | 是 |
| `meeting_interaction` | 举手/表情/文字互动 | 是 |

### 5.6 前端 Store 建议

现有 `meeting.ts` 中需要保证以下状态职责明确：

- `meetingDetail`
- `pendingTranscripts`
- `liveTranscriptBlocks`
- `liveSummaryText`
- `liveSummaryStatus`
- `interactionBubbles`
- `currentMeetingId`
- `shouldResumeCapture`

建议新增或明确以下状态：

- `activeTranscriptDraftByParticipant`
  - 当前每个参会人的临时 partial 文本
- `lastTranscriptFinalByParticipant`
  - 用于判断是否需要把 final 追加到当前连续段
- `currentScreenSharer`
  - 后续共享屏幕使用

### 5.7 前端刷新恢复

刷新后恢复流程保持如下：

1. 从 Pinia 恢复 `currentMeetingId`
2. 请求当前会议详情
3. 恢复 WebSocket 订阅
4. 恢复当前字幕正式内容
5. `partial` 临时内容允许丢失，不要求跨刷新恢复
6. 只有数据库会议状态为 `ACTIVE` 时，才允许自动进入房间
7. 如果数据库状态为 `CLOSING`、`CLOSED_SUCCESS`、`CLOSE_FAILED`，则不再自动进入房间

### 5.7.1 重新打开抽屉悬浮入口实时控制规则

页面中的“重新打开抽屉”悬浮入口，本质上属于“会议恢复入口”，必须与会议是否允许重新进入保持完全一致。

该入口不能根据以下信息决定是否显示：

1. 本地缓存里的 `meetingId`
2. 抽屉之前是否曾被打开
3. RTC owner 本地状态
4. 浏览器中是否还残留 LiveKit 连接
5. Worker 是否仍在补最后一批数据

该入口只能根据数据库返回的会议状态决定是否显示。

#### 显示规则

悬浮入口只在以下条件同时满足时显示：

1. 当前会议数据库状态为 `ACTIVE`
2. 当前用户仍是该会议有效参会人
3. 当前会议没有进入关闭流程

以下状态必须隐藏悬浮入口：

1. `CLOSING`
2. `CLOSED_SUCCESS`
3. `CLOSE_FAILED`

#### 推荐前端实现

建议前端统一收敛为一个派生状态，例如：

- `canResumeMeetingDrawer`

推导规则建议写死为：

- `session.status === 'ACTIVE'` -> `true`
- 其他状态 -> `false`

不要在多个组件中散落不同判断，以免出现：

1. 抽屉入口隐藏了
2. 但悬浮入口还在
3. 或某个页面刷新后仍能继续进入会议

#### 实时更新来源

该入口状态建议由以下两路实时维护：

1. 页面初始化 / 刷新
   - 通过会议详情接口获取数据库真实状态
2. 会议进行中
   - 通过 WebSocket 监听会议状态变化

一旦收到状态变更为：

1. `CLOSING`
2. `CLOSED_SUCCESS`
3. `CLOSE_FAILED`

前端必须立刻隐藏该入口，不等待下一次手动刷新。

#### 用户体验建议

推荐表现如下：

1. `ACTIVE`
   - 显示蓝色“重新打开抽屉”悬浮入口
2. `CLOSING`
   - 立刻隐藏该入口
   - 或短暂展示不可点击的“会议关闭中”提示态
3. `CLOSED_SUCCESS`
   - 不显示入口
4. `CLOSE_FAILED`
   - 普通用户不显示入口
   - 管理页可展示异常处理入口

### 5.8 前端多窗口原则

已有跨窗口 RTC owner 机制继续保留。

实时字幕显示不受 owner 限制：

- 所有窗口都可以展示字幕
- 只有 RTC owner 窗口负责本地麦克风发布
- 共享屏幕上线后，也建议只有当前 RTC owner 窗口允许发起共享动作
- 会议一旦进入 `CLOSING`，所有窗口都应立刻失去“恢复会议”和“重新进入会议”的资格

### 5.9 前端与共享屏幕的关系

共享屏幕上线后：

- 右侧字幕区仍然只消费转写事件
- 本阶段不接入视频理解或图片理解结果
- 前端单独展示当前共享状态和共享者
- 前端根据会议共享状态决定“共享屏幕”按钮是否可点击
- 当前已有共享者时，除共享者本人外，其他参会人的共享按钮必须禁用

### 5.10 共享屏幕展示规范

本阶段虽然不做视频理解，但共享屏幕本身的前端展示行为需要提前定清楚。

#### 目标

1. 任何参会人发起共享后，会议中的所有人都应实时看到共享画面
2. 共享画面应自动成为会议主视觉区的主内容
3. 参会人卡片区域在共享时自动退到辅助区
4. 共享画面支持“全屏主显示”和“缩小悬浮显示”两种模式

#### 默认行为

当有人开始共享屏幕时：

1. 主视觉区自动切换为共享屏幕内容
2. 共享屏幕默认以“大画面”方式展示
3. 参会人区域自动缩到主视觉区边缘或侧边辅助区域
4. 当前发言人高亮、禁麦状态、等待状态仍然保留在参会人卡片上

#### 共享按钮交互规则

前端需要严格区分两类用户：

1. 当前共享者本人
2. 非当前共享者

规则如下：

1. 当前无人共享时
   - 所有人都可点击“共享屏幕”
2. 当前有人共享时
   - 当前共享者按钮显示为“停止共享”
   - 其他所有人按钮置灰禁用
   - 禁用态提示：`当前已有他人正在共享屏幕`
3. 会议状态不是 `ACTIVE` 时
   - 所有人都不可发起共享

#### 主视觉区规则

共享屏幕开启后，会议布局建议分为三层：

1. 主视觉区
   - 显示共享屏幕
   - 占据会议内容区最大面积
2. 参会人辅助区
   - 显示参会人卡片
   - 不抢主视觉焦点
3. 右侧边栏
   - 显示实时字幕
   - 显示 AI 实时总结

#### 共享画面显示模式

共享画面需要支持以下两种模式：

1. `主显示模式`
   - 共享画面占据主视觉区
   - 用户进入会议后默认看到这种状态
   - 适合“正在演示”的会议场景

2. `缩小模式`
   - 共享画面缩为一个可见的小型悬浮窗
   - 主视觉区可回退给当前发言人区域或参会人宫格
   - 适合用户临时需要看更多参会人状态

#### 模式切换规则

建议提供两个显式动作：

1. `全屏查看共享`
   - 将共享画面切回主视觉区最大展示
2. `缩小共享`
   - 将共享画面收起到悬浮窗

如果浏览器允许，还可以增加：

3. `浏览器全屏`
   - 让共享屏幕所在主视觉区进入浏览器全屏模式

#### 缩小后的共享窗行为

共享画面缩小后，建议：

1. 仍然保持可见，不隐藏
2. 固定在主视觉区角落
3. 支持一键恢复到主显示模式
4. 缩小状态下不影响字幕边栏继续显示

#### 参会人区域行为

当共享屏幕处于主显示模式时：

1. 参会人区域不再占据主视觉区
2. 参会人卡片改为小尺寸辅助展示
3. 最多一行四个或按当前参与人数自动缩放
4. 说话脉冲、高亮、禁麦图标、等待 loading 继续保留

当共享屏幕被缩小后：

1. 参会人区域可以重新回到主视觉区
2. 共享画面保持缩小悬浮
3. 用户仍然能同时看到共享内容和参会人状态

#### 共享状态文案

共享开启后建议显示：

- `张三正在共享屏幕`

共享结束后建议：

- 自动退出共享主显示模式
- 主视觉区回退到“参会人主视图”或“当前发言人主视图”

#### 多人共享限制

本项目已确定：

1. 谁都可以发起共享
2. 但同一时刻只能有一个共享者

这是会议级互斥资源，不是普通本地 UI 状态。

因此前端需要满足：

1. 新共享发起前，必须先结束当前共享
2. 所有客户端对“当前共享者”保持一致
3. 不允许两个共享画面同时出现在主视觉区
4. 不允许在“共享中”状态下再弹出第二个系统共享选择器

#### 共享状态同步

建议共享状态至少同步以下字段：

- `meetingId`
- `sharerUserId`
- `sharerIdentity`
- `shareStartedAt`
- `shareStatus`
- `displayMode`

其中：

- `shareStatus`：`IDLE` / `SHARING`
- `displayMode`：`STAGE` / `MINI`

注意：

- `displayMode` 可以只作为前端本地偏好，不一定需要全员同步
- 但“谁在共享”必须全员同步
- “当前会议是否已经存在共享者”也必须全员同步
- 前端刷新会议详情时，应直接从会议详情接口拿到当前共享者状态，不从本地恢复

#### 共享结束后的回退逻辑

共享结束时：

1. 关闭共享轨道
2. 清空当前共享者状态
3. 主视觉区自动回退
4. 缩小悬浮窗自动消失

建议主视觉回退优先级：

1. 当前发言人主视图
2. 参会人宫格主视图
3. 默认会议占位视图

## 6. Python Worker Design

### 6.1 为什么实时 ASR 放在 Python Worker

这是当前最优路径，因为：

1. LiveKit 远端音频帧已经在 Python Worker 内部拿到了
2. 如果转移到 Java，需要额外桥接音频流
3. Worker 天然适合做长连接流式 ASR 会话管理
4. Java 更适合承载业务状态，而不是持续音频帧处理

### 6.2 Worker 职责

Worker 在新方案中的职责：

1. 订阅 LiveKit 远端音频轨
2. 为每个参会人建立独立的 Fun-ASR 会话
3. 按实时帧持续发送 PCM 数据
4. 接收 `partial / final`
5. 将识别结果继续上报给 Java `/rtc/transcript`
6. 在会议结束或参会人离开时优雅关闭会话

### 6.3 Worker 核心状态机

每个参会人一条 ASR 会话，状态机建议如下：

```text
IDLE
  -> 收到首个语音帧 -> STARTING
STARTING
  -> ASR 会话建立成功 -> STREAMING
STREAMING
  -> 持续发送音频帧
  -> 收到 partial 持续回调
  -> 收到 final 句级回调
  -> 持续静音超时 -> DRAINING
  -> 参会人离开 / 会议结束 -> DRAINING
DRAINING
  -> 停止发送
  -> 等待尾部 final
  -> 关闭会话 -> CLOSED
CLOSED
  -> 后续再说话则重新建会话
```

### 6.4 音频格式建议

推荐统一使用：

- PCM
- 16k 采样率
- 单声道
- 16-bit

因为这与当前 Worker 目标参数一致，也更适合实时语音识别。

### 6.5 发送帧策略

推荐按 Fun-ASR 官方实时 SDK 建议发送小帧。

建议初始参数：

- 帧时长：`100ms`
- 帧大小：由 `16000Hz * 1 声道 * 16bit` 推导
- 持续实时发送，不做 1 秒或 2 秒业务切片

发送策略：

1. Worker 收到 LiveKit 音频帧
2. 先进入极小缓冲区
3. 缓冲满 `100ms` 左右后立刻送给 Fun-ASR
4. 不等待整句、不等待整段

### 6.6 语音活动检测

Worker 仍然保留 VAD，但 VAD 的用途变为：

1. 避免长时间静音时无意义发送
2. 判断何时启动实时会话
3. 判断何时结束当前会话

VAD 不再作为“大切片边界”的主要驱动。

建议参数：

- `vad_threshold` 保持现有量级
- 连续静音 `500ms-1000ms` 视为句子尾部候选
- 静音到阈值后进入 `DRAINING`

### 6.7 会话粒度

强制要求：

- 一个参会人一个 ASR 会话
- 不允许全会议共用一个识别会话
- 不允许多个参会人的音频混流后统一识别

原因：

1. 便于保留“每个人的发言落库”
2. 便于按 `participantIdentity` 做字幕归属
3. 便于后续共享屏幕总结与发言人对齐

### 6.8 Partial / Final 语义

Worker 需要把阿里云实时识别结果标准化成当前 Java 侧已经能接受的两类：

- `partial`
- `final`

建议映射规则：

1. 阿里云中间增量结果 -> `partial`
2. 阿里云句级确认结果 -> `final`

Java 侧接口不需要感知阿里云原始事件名。

### 6.9 Java 上报协议保持不变

Worker 继续调用：

- `POST /cms/meeting/session/{meetingId}/rtc/transcript`

参数保持不变：

- `participantIdentity`
- `speakerDisplayName`
- `speakerUserId`
- `audioStartedAtMs`
- `audioEndedAtMs`
- `sequenceNo`
- `transcriptText`
- `status`

其中：

- `status = partial`
- `status = final`

### 6.10 `/rtc/chunk` 的处置

迁移完成后，`/rtc/chunk` 旧链路不再承担主流程职责。

建议分两阶段处理：

1. 第一阶段：保留接口但不再从 Worker 主流程调用
2. 第二阶段：确认线上无依赖后标记为废弃

不建议本次同步删除，以免影响回滚。

### 6.11 Worker 配置项

建议在 `xiaohe-worker` 增加以下环境变量：

| Key | 说明 |
|---|---|
| `DASHSCOPE_API_KEY` | 阿里云百炼 API Key |
| `FUN_ASR_MODEL` | 实时识别模型名 |
| `FUN_ASR_SAMPLE_RATE` | 采样率，建议 `16000` |
| `FUN_ASR_FRAME_MS` | 每帧发送时长，建议 `100` |
| `FUN_ASR_SILENCE_CLOSE_MS` | 静音结束会话阈值 |
| `FUN_ASR_CONNECT_TIMEOUT_MS` | 建链超时 |
| `FUN_ASR_READ_TIMEOUT_MS` | 流读取超时 |

建议下线或停用以下旧项：

- `MIMO_API_KEY`
- `mimo_chat_url`
- `mimo_asr_model`

### 6.12 Worker 日志与监控

每个参会人建议记录以下耗时点：

- ASR 会话建立开始时间
- ASR 会话建立成功时间
- 首帧发送时间
- 首个 partial 到达时间
- 首个 final 到达时间
- 会话关闭时间

建议输出指标：

- `meeting_id`
- `participant_identity`
- `user_id`
- `session_id`
- `partial_count`
- `final_count`
- `first_partial_latency_ms`
- `session_duration_ms`

### 6.13 Worker 异常恢复

需要覆盖以下场景：

1. 阿里云连接失败
2. 阿里云中途断开
3. Worker 与 Java 通信失败
4. 会议结束时仍有未收尾的会话
5. 参会人离开时会话尾字未返回

建议处理：

- 短暂网络抖动允许重连
- 单次会话失败不拖垮整个会议
- 未完成会话关闭时尽量等待 final
- 如果最终拿不到 final，至少清理状态并记录错误

## 7. Java Backend Design

### 7.1 Java 后端职责不变

Java 不直接连接阿里云实时 ASR。

Java 继续负责：

1. 会议权限校验
2. RTC 生命周期管理
3. Worker 鉴权
4. WebSocket 推送
5. 正式字幕落库
6. 实时总结、阶段总结、最终总结
7. 会议结束异步补尾
8. 共享屏幕互斥校验
9. 会议关闭状态机与 MQ 异步关闭链路

### 7.1.0 会议状态机与 MQ 异步关闭设计

会议关闭不再定义为“用户点击结束按钮即完全结束”，而是定义为一个有状态的异步流程。

#### 状态机目标

解决以下问题：

1. 结束会议接口耗时过长
2. 前端退出后仍能通过本地状态误恢复会议
3. LiveKit 关闭、Worker 停止、最终总结生成存在天然异步时间差
4. 关闭失败时缺少明确状态与补偿入口

#### 会议主状态

建议统一使用以下状态：

| 状态 | 含义 | 是否允许进入会议 |
|---|---|---|
| `ACTIVE` | 会议进行中 | 是 |
| `CLOSING` | 已发起关闭，后台正在执行关闭流程 | 否 |
| `CLOSED_SUCCESS` | 会议已完整关闭 | 否 |
| `CLOSE_FAILED` | 会议关闭流程失败 | 否 |

#### 状态流转

1. 创建会议后写入 `ACTIVE`
2. 主持人点击结束会议后：
   - `ACTIVE -> CLOSING`
3. Java 发送 MQ 关闭消息
4. MQ 消费端执行关闭链路
5. 根据最终结果回写：
   - 成功：`CLOSING -> CLOSED_SUCCESS`
   - 失败：`CLOSING -> CLOSE_FAILED`

#### 结束会议接口同步职责

结束会议接口同步阶段只做：

1. 权限校验
2. 校验当前状态必须为 `ACTIVE`
3. 更新数据库为 `CLOSING`
4. 记录关闭发起信息
5. 发送 MQ 消息
6. 立即返回成功

同步阶段不做：

1. 不等待 LiveKit 关闭完成
2. 不等待 Worker 停止
3. 不等待最终总结生成
4. 不等待钉钉发送

#### MQ 关闭链路职责

MQ 消费端负责：

1. 停止 RTC Worker
2. 关闭 LiveKit 房间或 RTC 资源
3. 等待最后的转写 final 补齐
4. 生成最终总结
5. 发送钉钉纪要
6. 回写最终关闭状态

#### 成功回写

MQ 关闭成功后应回写：

1. `status = CLOSED_SUCCESS`
2. `ended_at`
3. `closed_at`
4. `close_result = SUCCESS`

#### 失败回写

MQ 关闭失败后应回写：

1. `status = CLOSE_FAILED`
2. `close_result = FAILED`
3. `last_error`

#### 幂等要求

该链路必须幂等：

1. `ACTIVE` 之外的会议再次点击结束，不得重复发起新的关闭流程
2. MQ 重复消费时，若已是 `CLOSED_SUCCESS`，直接忽略
3. MQ 重复消费时，若已是 `CLOSE_FAILED`，应转入重试或补偿链路，而不是重复普通关闭

#### 超时补偿

如果 MQ 已发送但长时间未收到成功或失败结果，必须有超时补偿机制，避免会议永久停留在 `CLOSING`。

建议：

1. 记录 `close_trace_id`
2. 记录 `closing_started_at`
3. 后台定时任务扫描超时中的会议
4. 超时后写 `CLOSE_FAILED` 或进入人工补偿

### 7.1.1 共享屏幕后端限制原则

共享屏幕必须由后端做最终限制，不能只依赖前端按钮禁用。

后端必须保证：

1. 同一会议同一时刻最多只有一个共享者
2. 非 `ACTIVE` 状态会议不允许开始共享
3. 已存在共享者时，新的共享请求必须被拒绝
4. 当前共享者本人可以停止共享

### 7.1.2 为什么前后端都要限制

只做前端限制不够，原因包括：

1. 两个用户可能几乎同时点击共享
2. 某个窗口状态同步可能延迟
3. 多窗口可能出现旧状态残留
4. 外部请求可能绕过前端直接调接口

因此共享屏幕必须定义为“会议级互斥资源”，后端是最终裁决者。

### 7.1.3 共享屏幕接口建议

建议后端至少提供两类动作：

1. `start share`
2. `stop share`

推荐语义：

- 发起共享前：
  - 校验会议状态必须是 `ACTIVE`
  - 校验当前用户是有效参会人
  - 校验当前会议没有其他活跃共享者
- 停止共享时：
  - 校验当前用户就是共享者本人，或具备主持人强制停止权限

共享状态的唯一事实来源建议固定为：

- `cms_meeting_session` 当前会议记录上的共享字段

本期不单独新增“当前共享状态表”，避免状态源分叉。

### 7.1.4 共享开始失败时的返回语义

如果当前已有共享者，后端应明确返回业务错误，例如：

- `当前已有其他参会人正在共享屏幕`

前端收到后：

1. 保持按钮禁用态
2. 不切换主视觉区
3. 不弹出系统共享选择器重试

### 7.1.5 并发保护

共享开始请求最容易出现并发竞争。

典型冲突场景：

1. A 查询时发现没人共享
2. B 查询时也发现没人共享
3. A、B 同时提交开始共享

因此后端不能只做普通查询判断，必须增加会议级并发保护。

推荐可选方案：

1. 数据库排他更新
2. Redis 分布式锁
3. 会议级互斥锁
4. 乐观锁加二次校验

当前项目如果追求实现成本和稳定性平衡，建议采用：

- `会议级互斥锁` 或 `Redis 锁`

目标是保证“同一会议一次只能成功一个共享开始请求”。

### 7.1.6 共享状态广播

共享状态变化后，后端需要广播会议事件给所有客户端。

建议单独事件类型：

- `meeting_screen_share_state`

推荐字段：

- `meetingId`
- `shareStatus`
- `sharerUserId`
- `sharerIdentity`
- `sharerName`
- `shareStartedAt`

客户端收到后：

1. 共享者本人按钮变为“停止共享”
2. 其他人按钮变为禁用
3. 主视觉区切换到共享显示模式

### 7.1.7 共享结束恢复

共享结束后，后端需要：

1. 清空会议当前共享者状态
2. 广播 `shareStatus = IDLE`
3. 允许其他参会人重新发起共享
4. 通知前端主视觉区回退

### 7.2 `/rtc/transcript` 语义

现有 `/rtc/transcript` 保持不变。

Java 处理逻辑建议严格分为两条：

#### `partial`

- 仅推送 WebSocket
- 不落库
- 不触发阶段总结
- 不触发最终总结
- 不计入正式 transcript 数量

#### `final`

- 落库
- 推送 WebSocket
- 进入实时总结输入流
- 根据节流规则尝试触发实时总结
- 根据条件尝试触发阶段总结

### 7.2.1 Fun-ASR 结果映射规则

为了避免 Python、Java 两端各自猜测，Fun-ASR 结果需要先在 Worker 侧标准化，再上报 Java。

#### 统一规则

1. 阿里云中间增量结果 -> `partial`
2. 阿里云句级确认结果 -> `final`
3. 每个 `final` 都必须带上稳定的 `sequenceNo`
4. `partial` 使用当前正在生成的同一 `sequenceNo`

#### 时间字段规则

建议：

1. `audioStartedAtMs`
   - 取该句级发言段开始时间
2. `audioEndedAtMs`
   - 取当前 partial 或 final 的最新尾部时间

如果阿里云实时结果本身提供句级时间戳，则优先使用阿里云返回时间戳；
如果没有足够精确的时间戳，则使用 Worker 侧音频帧累计时间。

#### partial 去重规则

Worker 侧应避免重复上报完全相同的 partial 文本。

建议：

1. 若本次 partial 与上一次上报文本完全一致，则不重复上报
2. 若本次 partial 只是更长的累积文本，则覆盖更新前端临时显示

#### final 合并防重规则

Java 在“连续发言合并落库”时，需要避免同一句被重复 append。

建议：

1. 如果新 `final` 文本与上一条已保存文本完全相同，则忽略
2. 如果新 `final` 文本是上一条文本的完整扩展，则只追加差量文本
3. 如果新 `final` 文本与上一条无前缀关系，则按新段处理或走更严格比对逻辑

### 7.3 正式字幕落库策略

为满足“每个人发言仍然落库”，但又避免碎片化，建议改为“连续发言合并落库”。

#### 目标

数据库里保存的是“连续发言段”，不是“每个 100ms / 每次 final 一条碎片句”。

#### 合并条件

满足以下条件时，新的 `final` 不插新记录，而是合并到上一条：

1. 同 `meeting_id`
2. 同 `participant_identity`
3. 同 `source_type = RTC_PARTICIPANT`
4. 新旧记录时间间隔小于 `1500ms`
5. 新文本不是旧文本的重复覆盖
6. 上一条记录尚可视为同一连续发言段

#### 合并方式

1. 保留上一条 transcript 主键
2. 追加 `transcript_text`
3. 更新 `audio_ended_at`
4. 更新 `chunk_ended_at`
5. 更新 `sequence_no` 为最新值或保留最后值

#### 不合并场景

以下情况直接新建 transcript：

1. 说话人变化
2. 间隔太长
3. 语义明显已经结束
4. 来源不是 RTC 说话轨
5. 是互动消息而非语音

### 7.4 互动消息和语音的关系

当前互动消息包括：

- `HAND`
- `EMOJI`
- `TEXT`

这些消息保持现有逻辑：

1. 继续可以落到 `cms_meeting_transcript`
2. `source_type = MEETING_INTERACTION`
3. 继续进入实时总结和最终总结输入

语音转写迁移到 Fun-ASR 后，不改变互动消息链路。

### 7.5 实时总结输入流

实时总结不应直接消费 partial。

建议只消费以下输入：

1. 已确认并合并后的 RTC 语音段
2. 互动消息
3. 本阶段不接入屏幕理解结果

这样总结文本更稳、更像纪要，不容易重复抖动。

### 7.6 阶段总结触发

保留当前按节流触发阶段总结的整体思路。

建议阶段总结基于：

- 新增的正式 transcript 数量
- 距上次阶段总结的时间间隔

不建议因 partial 高频触发总结。

### 7.7 最终总结触发

保持当前“结束会议前端秒退，后端异步补尾”的原则。

结束会议后的后端流程：

1. 先把会议数据库状态改为 `CLOSING`
2. 前端立即退出会议 UI
3. Worker 异步停止
4. 等待最后一批 final 到达
5. Java 补做最终总结
6. 落库并发送钉钉

最终总结的正式生成时机应位于：

1. Worker 尾部转写已补齐之后
2. MQ 关闭链路末尾
3. `CLOSED_SUCCESS` 回写前或回写时

### 7.8 Worker 鉴权

继续复用当前 worker internal token 模式。

不建议让 Java 直接信任公网请求。

### 7.9 Java 性能日志

Java 侧建议新增以下日志点：

- `receiveTranscript` 收到 partial 时间
- `receiveTranscript` 收到 final 时间
- final 是“新增落库”还是“合并到上一条”
- 每次实时总结输入条数
- 每次实时总结输出长度
- 会议从 `ACTIVE -> CLOSING -> CLOSED_SUCCESS/CLOSE_FAILED` 的完整耗时
- `close_trace_id`

## 8. Database Design

### 8.1 保留现有主表

以下表继续保留：

- `cms_meeting_session`
- `cms_meeting_participant`
- `cms_meeting_transcript`
- `cms_meeting_summary`

### 8.1.1 `cms_meeting_session` 状态字段语义

`cms_meeting_session.status` 建议承载会议主状态：

- `ACTIVE`
- `CLOSING`
- `CLOSED_SUCCESS`
- `CLOSE_FAILED`

如果当前代码中仍使用 `ENDED`，建议本次统一迁移，避免新旧语义共存。

### 8.2 `cms_meeting_transcript` 新语义

迁移后建议把 `cms_meeting_transcript` 的语义明确为：

“会议正式事实流”

包含：

- 已确认 RTC 发言段
- 已确认互动消息

不包含：

- partial 临时字幕

### 8.3 现有字段可继续复用

当前已经存在并可继续使用的字段：

- `meeting_id`
- `participant_id`
- `user_id`
- `display_name`
- `transcript_text`
- `audio_started_at`
- `audio_ended_at`
- `participant_identity`
- `rtc_track_id`
- `chunk_started_at`
- `chunk_ended_at`
- `source_type`
- `sequence_no`
- `create_by`
- `create_time`

### 8.4 推荐新增字段

虽然不是强制，但建议为后续维护和排障增加以下字段：

| 字段 | 类型建议 | 说明 |
|---|---|---|
| `asr_provider` | varchar | 当前转写来源，如 `ALIYUN_FUN_ASR` |
| `merged_segment_count` | int | 当前 transcript 合并了多少个 final 片段 |
| `asr_session_id` | varchar | 对应 ASR 会话 ID，便于排障 |

对于 `cms_meeting_session`，建议补充以下字段：

| 字段 | 类型建议 | 说明 |
|---|---|---|
| `closing_started_at` | datetime | 开始关闭时间 |
| `closed_at` | datetime | 最终关闭完成时间 |
| `close_requested_by` | varchar | 发起关闭的人 |
| `close_result` | varchar | `SUCCESS` / `FAILED` |
| `close_trace_id` | varchar | MQ 关闭链路追踪 ID |
| `current_share_user_id` | bigint | 当前共享者用户 ID |
| `current_share_identity` | varchar | 当前共享者 identity |
| `current_share_started_at` | datetime | 当前共享开始时间 |

### 8.5 推荐索引

为支持“连续发言合并查询”，建议新增索引：

- `(meeting_id, participant_identity, source_type, id desc)`
- `(meeting_id, create_time, id)`

### 8.6 后续共享屏幕表建议

本阶段不要求建表。

如果后续要做“抽帧图片理解”，建议新增新表，不与 transcript 混表：

`cms_meeting_screen_event`

建议字段：

| 字段 | 说明 |
|---|---|
| `id` | 主键 |
| `meeting_id` | 会议 ID |
| `user_id` | 共享人 |
| `participant_identity` | 共享人身份 |
| `event_type` | `SCREEN_START` / `SCREEN_STOP` / `SCREEN_FRAME` / `SCREEN_SUMMARY` |
| `asset_url` | 截图地址，后续也可扩展为短视频地址 |
| `frame_started_at` | 抽帧时间窗开始时间 |
| `frame_ended_at` | 抽帧时间窗结束时间 |
| `understanding_text` | MiMo 返回的图片理解结果 |
| `model_provider` | 模型来源 |
| `create_time` | 创建时间 |

这张表不在本次实时 ASR 迁移中必须落地，但建议现在就预留设计。

共享状态的当前唯一事实来源固定为 `cms_meeting_session` 上的共享字段。

这样前端在恢复会议详情时，可以直接拿到当前共享状态。

## 9. Summary And Screen Understanding

### 9.1 能力分工

迁移后模型职责明确如下：

- Fun-ASR：只做实时语音转写
- MiMo：做实时总结、阶段总结、最终总结

### 9.2 为什么不让 Fun-ASR 做总结

因为本项目的核心总结需求不仅有语音，还有：

- 举手
- 表情
- 文本互动
- 后续可能接入的抽帧图片理解

MiMo 更适合承担这类多模态整合能力。

### 9.3 实时总结输入

本阶段实时总结不接入共享屏幕理解。

本阶段实时总结输入建议按时间窗聚合，而不是谁先回来就马上拼一句：

时间窗建议：

- `5s`
- 或 `10s`

每个时间窗输入：

1. 该时间窗确认后的语音发言段
2. 该时间窗互动消息

后续如果要做低成本屏幕理解，优先方案是：

1. 共享屏幕时定时抽帧
2. 把图片发送给 MiMo 做单张图片理解
3. 将返回的图片理解结果并入实时总结和最终总结输入流

### 9.4 时间差处理

因为三路数据速度不同：

- 互动消息最快
- Fun-ASR 转写次之
- 屏幕理解最慢

所以实时总结允许延迟补齐：

1. 先出草稿
2. 后到的转写或画面理解回来后，覆盖更新该时间窗总结
3. 前端表现为“AI 正在整理和润色”

### 9.5 最终总结

最终总结必须重新基于全量数据生成，不直接拼接实时总结。

输入包括：

1. 全量正式 transcript
2. 全量互动消息
3. 如果未来启用抽帧图片理解，则再加入全量图片理解结果

## 10. API And Message Contract

### 10.1 Java HTTP 接口

本次迁移后建议保留不变的接口：

- `POST /cms/meeting/session/{meetingId}/rtc/token`
- `POST /cms/meeting/session/{meetingId}/rtc/start`
- `POST /cms/meeting/session/{meetingId}/rtc/stop`
- `POST /cms/meeting/session/{meetingId}/rtc/transcript`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-started`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-stopped`
- `POST /cms/meeting/session/{meetingId}/rtc/worker-heartbeat`

建议废弃但暂不删除：

- `POST /cms/meeting/session/{meetingId}/rtc/chunk`

### 10.2 `rtc/transcript` 参数协议

| 参数 | 必填 | 说明 |
|---|---|---|
| `participantIdentity` | 是 | 例如 `user-1` |
| `speakerDisplayName` | 是 | 前端展示名 |
| `speakerUserId` | 否 | 系统用户 ID |
| `audioStartedAtMs` | 是 | 本段音频起始时间 |
| `audioEndedAtMs` | 是 | 本段音频结束时间 |
| `sequenceNo` | 是 | 递增序号 |
| `transcriptText` | 是 | 当前文本 |
| `status` | 是 | `partial` 或 `final` |

### 10.3 WebSocket 事件协议

建议保持现有 `meeting_*` 命名不变。

#### `meeting_state_changed`

建议数据：

| 字段 | 说明 |
|---|---|
| `meetingId` | 会议 ID |
| `status` | `ACTIVE` / `CLOSING` / `CLOSED_SUCCESS` / `CLOSE_FAILED` |
| `updatedAt` | 状态更新时间 |
| `closeResult` | 可选，`SUCCESS` / `FAILED` |
| `lastError` | 可选，错误原因 |

该事件用于：

1. 关闭“重新打开抽屉”入口
2. 刷新会议入口可用性
3. 提示会议已进入关闭流程

#### `meeting_transcript_partial`

建议数据：

| 字段 | 说明 |
|---|---|
| `participantIdentity` | 发言人 identity |
| `userId` | 用户 ID |
| `displayName` | 显示名 |
| `transcriptText` | 当前 partial 文本 |
| `audioStartedAt` | 起始时间 |
| `audioEndedAt` | 当前音频末尾时间 |

#### `meeting_transcript`

建议数据：

| 字段 | 说明 |
|---|---|
| `id` | transcript 主键 |
| `meetingId` | 会议 ID |
| `participantIdentity` | 发言人 identity |
| `userId` | 用户 ID |
| `displayName` | 显示名 |
| `transcriptText` | 正式文本 |
| `audioStartedAt` | 起始时间 |
| `audioEndedAt` | 结束时间 |
| `sourceType` | `RTC_PARTICIPANT` 或 `MEETING_INTERACTION` |

#### `meeting_live_summary`

建议数据：

| 字段 | 说明 |
|---|---|
| `summaryText` | 当前最新实时总结 |
| `sourceTranscriptCount` | 当前已消费 transcript 数 |
| `updatedAt` | 最近更新时间 |

#### `meeting_screen_share_state`

建议数据：

| 字段 | 说明 |
|---|---|
| `meetingId` | 会议 ID |
| `shareStatus` | `IDLE` / `SHARING` |
| `sharerUserId` | 当前共享者用户 ID |
| `sharerIdentity` | 当前共享者 identity |
| `sharerName` | 当前共享者显示名 |
| `shareStartedAt` | 当前共享开始时间 |

该事件用于：

1. 控制共享按钮禁用态
2. 控制主视觉区切换
3. 控制共享结束后的恢复逻辑

## 11. Deployment And Configuration

### 11.1 前端

前端不新增任何模型密钥配置。

### 11.2 Java

Java 继续保留：

- MiMo 总结相关配置
- DingTalk 配置
- LiveKit 配置
- Worker internal token

Java 不保存阿里云实时 ASR API Key。

### 11.3 Python Worker

Python Worker 保存阿里云实时转写配置。

建议配置方式：

```env
DASHSCOPE_API_KEY=***
FUN_ASR_MODEL=fun-asr-realtime
FUN_ASR_SAMPLE_RATE=16000
FUN_ASR_FRAME_MS=100
FUN_ASR_SILENCE_CLOSE_MS=800
WORKER_INTERNAL_TOKEN=***
JAVA_BACKEND_URL=http://localhost:8002
```

### 11.4 凭证安全

必须执行以下规则：

1. 所有密钥只放环境变量
2. 不写入前端
3. 不写入仓库
4. 不写入静态配置文件
5. 如有聊天窗口中暴露过旧密钥，必须旋转

## 12. Rollout Plan

### Phase 1

只替换 Worker 的 ASR 来源：

1. Worker 改接 Fun-ASR
2. Java `/rtc/transcript` 不变
3. 前端不改协议

目标：

- 尽快验证首字速度与稳定性

### Phase 2

优化 Java 落库：

1. 引入连续发言合并
2. 验证数据库文本颗粒度

目标：

- 避免碎片化 transcript

### Phase 3

优化总结输入：

1. 实时总结只吃确认后的连续发言流
2. 阶段总结和最终总结统一从正式数据生成

目标：

- 总结更稳定

### Phase 3.5

补会议状态机与异步关闭链路：

1. 引入 `CLOSING`
2. 引入 `CLOSED_SUCCESS`
3. 引入 `CLOSE_FAILED`
4. 引入 MQ 关闭 LiveKit / Worker
5. 前端入口与悬浮入口只认数据库状态

目标：

- 解决结束会议后仍能误恢复进入会议的问题
- 解决结束会议接口过慢的问题

### Phase 4

如后续预算允许，再接入共享屏幕抽帧图片理解：

1. 补屏幕状态链路
2. 增加 `cms_meeting_screen_event`
3. 对共享屏幕按时间窗抽帧
4. MiMo 理解图片并并入总结输入

目标：

- 实现低成本的“边看屏幕边总结”

## 13. Acceptance Criteria

### 13.1 实时转写

- 首字出现时间目标 `< 1.5s`
- 连续说话刷新间隔目标 `0.3s - 1.0s`
- 两位参会人同时发言时无明显串行阻塞
- partial 能稳定显示
- final 能稳定确认

### 13.2 数据库

- 不落 partial
- 语音 transcript 为连续发言段
- 每个人发言归属正确
- 互动消息不受影响

### 13.3 总结

- 实时总结仍能持续更新
- 阶段总结能正常触发
- 最终总结能正常生成并发送

### 13.4 前端

- 刷新不丢正式字幕
- 多窗口可同时看字幕
- 结束会议后不会误恢复进入会议
- 只有数据库状态为 `ACTIVE` 时才显示“重新打开抽屉”
- 会议进入 `CLOSING` 后，所有恢复入口都实时关闭

### 13.5 关闭链路

- 结束会议接口应秒级返回
- 会议关闭流程通过 MQ 异步完成
- MQ 成功后数据库写入 `CLOSED_SUCCESS`
- MQ 失败后数据库写入 `CLOSE_FAILED`
- `CLOSING` 状态不会永久卡死，存在超时补偿

## 14. Risks

1. 阿里云实时识别事件格式与当前 `partial/final` 语义并不完全一一对应，需要做标准化
2. 如果 final 回调粒度过细，数据库仍然可能碎片化，因此 Java 合并逻辑是必须项
3. 会话关闭过快可能丢最后一个 final，需要 Worker 做尾包等待
4. 共享屏幕上线后，如果没有独立屏幕事件表，后续总结对齐会变乱
5. 如果继续保留旧 `/rtc/chunk` 但未标记废弃，后续维护容易混淆链路

## 15. File-Level Change Checklist

### 15.1 前端

- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/components/global-meeting-drawer/index.vue`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/stores/modules/meeting.ts`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaoheDOM/src/composables/use-livekit-room.ts`

### 15.2 Python Worker

- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/asr_client.py`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/participant_stream.py`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/livekit_runner.py`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/config.py`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-worker/app/models.py`

### 15.3 Java

- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingRtcController.java`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingRtcServiceImpl.java`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingServiceImpl.java`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-cms/src/main/resources/mapper/cms/CmsMeetingMapper.xml`
- `/Users/guitarxiaohe/Desktop/xiaoheCode/sprintboot/xiaohe-admin/src/main/resources/application.yml`

## 16. Official References

- [Fun-ASR 实时 Python SDK](https://help.aliyun.com/zh/model-studio/fun-asr-realtime-python-sdk)
- [Fun-ASR 实时 API 参考](https://help.aliyun.com/zh/model-studio/fun-asr-real-time-speech-recognition-api-reference/)
- [实时语音识别总览](https://help.aliyun.com/zh/model-studio/real-time-speech-recognition-user-guide)
- [语音识别模型选型](https://help.aliyun.com/zh/model-studio/asr-model/)
