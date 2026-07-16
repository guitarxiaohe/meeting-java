# 会议助手设计

## 1. 目标

在 `sprintboot` 仓库中新增一个“会议助手”业务能力：

- 前端放在 `xiaoheDOM`，使用现有 Vue 3 + Vite + TypeScript 技术栈
- 页面使用独立路由
- 直接复用当前登录系统，不再手动输入姓名
- 后端放在 `xiaohe-cms` 模块
- 创建会议时由创建者选择参会人，通过现有 `/ws/notify` 推送会议邀请弹窗
- 被邀请人点击弹窗后进入会议页并加入会议
- 浏览器上传麦克风音频，后端调用小米 ASR 转写
- 周期生成阶段总结，结束后生成最终纪要并发送到钉钉
- 数据库存储会议主表、参会人、转写明细、阶段总结
- 页面刷新后通过 Pinia 持久化 + 后端数据库恢复当前会议和实时数据，并自动尝试恢复录音

## 2. 范围

本次实现包含：

- 登录态用户发起会议
- 选择指定参会人发起会议邀请
- 在线用户 WebSocket 邀请弹窗
- 离线用户待加入会议恢复
- 单独会议路由页
- 实时转写、阶段总结、最终纪要
- 钉钉发送
- 页面刷新恢复

本次不包含：

- 房间号加入
- 未登录访问
- 多会议并发主持人权限复杂控制
- 多实例 WebSocket 在线状态共享
- 视频能力

## 3. 关键决策

### 3.1 身份来源

直接使用现有登录系统中的当前用户信息：

- `userId`
- `nickName`
- 无 `nickName` 时使用 `userName`

### 3.2 邀请方式

不使用房间号。创建者在会议页中选择参会人，后端创建会议并通过 `/ws/notify` 推送邀请消息。邀请消息点击后跳转到会议助手路由，并自动加入对应会议。

### 3.3 实时通道

复用现有 `/ws/notify`，不额外新增第二条 WebSocket 通道。

消息分为两类：

- 邀请通知：使用现有通知弹窗能力
- 会议事件：通过同一通道发送 `meeting_*` 消息类型，前端会议 store 消费

### 3.4 刷新恢复

前端使用 Pinia 存会议上下文，并手动持久化。刷新后：

1. 从 Pinia 恢复 `meetingId`
2. 调后端接口取当前会议详情
3. 重连 `/ws/notify`
4. 自动尝试恢复麦克风采集
5. 若浏览器阻止自动恢复，则提示用户继续采集

真实会议数据以后端数据库为准，Pinia 只保存上下文和恢复标记。

## 4. 数据库设计

### 4.1 `cms_meeting_session`

- `id`
- `title`
- `status`
- `host_user_id`
- `host_user_name`
- `host_nick_name`
- `started_at`
- `ended_at`
- `last_stage_summary_at`
- `final_summary`
- `last_error`
- `create_by`
- `create_time`
- `update_by`
- `update_time`
- `remark`

### 4.2 `cms_meeting_participant`

- `id`
- `meeting_id`
- `user_id`
- `user_name`
- `nick_name`
- `is_host`
- `invite_status`：`PENDING` / `ACCEPTED` / `DECLINED`
- `invite_sent_at`
- `accepted_at`
- `left_at`
- `create_by`
- `create_time`
- `update_by`
- `update_time`

> 离线邀请能力通过 `invite_status` 落在参会人表中，不额外增加邀请表。

### 4.3 `cms_meeting_transcript`

- `id`
- `meeting_id`
- `participant_id`
- `user_id`
- `display_name`
- `transcript_text`
- `audio_started_at`
- `audio_ended_at`
- `create_by`
- `create_time`

### 4.4 `cms_meeting_summary`

- `id`
- `meeting_id`
- `summary_type`：`STAGE` / `FINAL`
- `summary_index`
- `summary_text`
- `source_transcript_count`
- `create_by`
- `create_time`

## 5. 后端架构

后端代码放到 `xiaohe-cms`：

- `domain`
- `mapper`
- `service`
- `service.impl`
- `mapper xml`

接口 Controller 放在 `xiaohe-cms` 的业务包中，沿用现有 CMS 模块风格。

核心服务：

1. 会议会话服务
   - 创建会议
   - 邀请用户
   - 接受邀请
   - 查询当前会议
   - 结束会议
2. 转写服务
   - 接收音频块
   - 调用小米 ASR
   - 写入转写明细
3. 总结服务
   - 判断是否需要阶段总结
   - 调用 AI 总结模型
   - 写入阶段总结/最终纪要
4. 推送服务
   - 通过 `NotifyPushService` 推送邀请和会议事件
   - 通过钉钉 webhook 发送阶段总结/最终纪要

## 6. 前端架构

前端代码放到 `xiaoheDOM`，新增独立路由：

- `/meeting-assistant`

新增内容：

1. API 模块
2. 会议类型定义
3. 会议 Pinia store
4. 会议页面
5. WebSocket 消息分流逻辑扩展

页面分三态：

- 无活动会议：展示“发起会议”表单和待加入会议列表
- 活动会议中：展示参会人、转写、阶段总结、最终纪要
- 会议结束后：展示最终结果

## 7. 接口设计

- `POST /cms/meeting/session`
  - 创建会议并发送邀请
- `GET /cms/meeting/session/current`
  - 获取当前登录人的进行中会议
- `GET /cms/meeting/session/pending`
  - 获取当前登录人的待加入会议
- `POST /cms/meeting/session/{meetingId}/accept`
  - 接受邀请并加入会议
- `GET /cms/meeting/session/{meetingId}`
  - 获取会议详情
- `POST /cms/meeting/session/{meetingId}/stop`
  - 主持人结束会议
- `POST /cms/meeting/session/{meetingId}/audio`
  - 上传单个音频块
- `POST /cms/meeting/session/{meetingId}/resend-final-summary`
  - 重发最终纪要

## 8. WebSocket 消息协议

继续使用 `WsMessage`，新增 `data` 字段承载会议事件。

消息类型：

- `notice`
  - 用于会议邀请弹窗
- `meeting_state`
- `meeting_transcript`
- `meeting_stage_summary`
- `meeting_final_summary`
- `meeting_closed`

## 9. 刷新恢复

Pinia 持久化内容：

- `currentMeetingId`
- `shouldResumeCapture`
- `lastInviteIds`

刷新恢复流程：

1. Store 初始化恢复上下文
2. 调当前会议接口校验会议仍存在
3. 拉取会议详情
4. 自动尝试重连音频采集
5. 成功则继续转写，失败则提示重新授权

## 10. 异常处理

- token 失效：复用现有登录失效逻辑
- 用户不在线：邀请落在 `PENDING`，后续可从待加入会议进入
- 用户刷新页面：恢复当前会议，不丢数据
- 麦克风权限失败：不退出会议，只提示继续采集
- ASR 调用失败：当前片段失败，不中断会议
- 总结失败：记录错误，不中断会议
- 钉钉发送失败：保留重发能力

## 11. 成功标准

- 登录用户能在独立路由页发起会议
- 发起会议时可以选择参会人并发送邀请
- 在线参会人收到弹窗并可点击进入
- 离线参会人后续登录可看到待加入会议
- 上传音频后可得到带真实姓名的转写
- 阶段总结和最终纪要能落库
- 页面刷新后不丢当前会议内容，并自动尝试恢复录音
- 最终纪要可发送到钉钉
