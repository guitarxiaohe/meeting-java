# 会议公开链接与微信快速登录方案

## 1. 目标

会议链接允许未登录用户打开，但未登录状态只能查看会议基础信息。会议发言、发表情、发送文字互动、举手、屏幕共享、结束会议等动作必须登录。

快速登录优先接入微信小程序登录。用户从会议链接进入后，用微信快速完成登录，登录成功后继续回到原会议。

## 2. 结论

第一阶段采用小程序 `wx.login` + 后端 `code2Session` 的方式。原因：

- 个人主体更容易落地小程序登录。
- 不依赖 PC 网站应用扫码登录审核。
- 可以满足“快速登录后加入会议”的核心诉求。

PC 网页扫码登录作为第二阶段：PC 页面展示小程序码，用户微信扫码后在小程序完成登录，PC 端通过轮询或 WebSocket 获得登录结果。

## 3. 用户流程

### 3.1 未登录打开会议链接

1. 用户打开链接：

```text
https://www.guitarxiaohe.top/meeting/public?code={publicCode}
```

2. 前端调用免登录接口：

```http
GET /cms/meeting/public/{publicCode}
```

3. 页面展示会议基础信息：

- 会议标题
- 主持人昵称
- 会议状态
- 会议开始时间
- 参会人数
- 登录后可用功能提示

4. 互动按钮都显示为登录态入口：

- 加入语音
- 发表情
- 发送文字
- 举手
- 共享屏幕

点击后进入微信快速登录。

### 3.2 手机微信内打开

1. 前端检测微信环境。
2. 引导打开小程序，携带 `publicCode`。
3. 小程序调用 `wx.login` 获取 `code`。
4. 小程序调用后端：

```http
POST /auth/wechat/mini-login
```

5. 后端签发系统 JWT。
6. 小程序进入会议详情，或者跳回 H5 带上登录态。

### 3.3 普通手机浏览器打开

1. 显示“微信快速登录”按钮。
2. 点击后打开小程序 scheme 或展示小程序码。
3. 用户完成微信登录后进入会议。

### 3.4 PC 浏览器打开

第一阶段：

- 显示会议只读页。
- 显示“小程序扫码登录”二维码。
- 用户扫码后在手机端登录并进入会议。

第二阶段：

- PC 生成一次性 `loginTicket`。
- PC 页面轮询：

```http
GET /auth/wechat/scan-status?ticket={ticket}
```

- 小程序扫码登录后绑定 `ticket`。
- PC 获得 JWT 后自动进入会议。

## 4. 权限边界

| 能力 | 未登录 | 已登录 |
|---|---:|---:|
| 打开公开会议链接 | 可以 | 可以 |
| 查看会议基础信息 | 可以 | 可以 |
| 查看参会人数 | 可以 | 可以 |
| 查看完整参会人列表 | 不建议 | 可按权限 |
| 查看实时转写 | 不建议 | 可按权限 |
| 查看会议总结 | 不建议 | 可按权限 |
| 获取 RTC Token | 不可以 | 可以 |
| 加入语音发言 | 不可以 | 可以 |
| 发表情/文字/举手 | 不可以 | 可以 |
| 屏幕共享 | 不可以 | 可以 |
| 结束会议 | 不可以 | 仅主持人 |

## 5. 数据库设计

### 5.1 会议公开码

给 `cms_meeting_session` 增加公开访问码。

```sql
alter table cms_meeting_session
    add column public_code varchar(64) null comment '会议公开访问码' after rtc_room_name,
    add unique key uk_cms_meeting_public_code (public_code);
```

生成规则：

- 创建会议时生成。
- 不可猜，不能用连续 ID。
- 建议使用 128 bit 随机值再做 URL-safe 编码。
- 示例：`mh_7Tn9Qp4L2xY8cR6vA3sD`

### 5.2 微信用户绑定

新增微信账号绑定表，避免直接把微信字段塞进 `sys_user`。

```sql
create table sys_user_wechat_bind (
    id bigint not null auto_increment comment '主键',
    user_id bigint not null comment '系统用户ID',
    openid varchar(64) not null comment '微信openid',
    unionid varchar(64) null comment '微信unionid',
    appid varchar(64) not null comment '微信应用appid',
    bind_type varchar(32) not null default 'MINI_PROGRAM' comment '绑定类型',
    nickname varchar(64) null comment '微信昵称',
    avatar varchar(512) null comment '微信头像',
    create_time datetime default current_timestamp comment '创建时间',
    update_time datetime default current_timestamp on update current_timestamp comment '更新时间',
    primary key (id),
    unique key uk_wechat_openid_appid (openid, appid),
    key idx_wechat_user_id (user_id)
) comment='用户微信绑定表';
```

### 5.3 PC 扫码登录票据

第二阶段需要。

```sql
create table sys_wechat_login_ticket (
    ticket varchar(64) not null comment '扫码登录票据',
    public_code varchar(64) null comment '会议公开码',
    status varchar(32) not null comment 'PENDING/CONFIRMED/EXPIRED',
    user_id bigint null comment '确认登录用户ID',
    token varchar(512) null comment '临时返回token，可只存redis',
    expire_time datetime not null comment '过期时间',
    create_time datetime default current_timestamp comment '创建时间',
    update_time datetime default current_timestamp on update current_timestamp comment '更新时间',
    primary key (ticket),
    key idx_ticket_status_expire (status, expire_time)
) comment='微信扫码登录票据';
```

MVP 可以先不建这张表，使用 Redis 存票据。

## 6. 后端接口设计

### 6.1 公开会议信息

免登录。

```http
GET /cms/meeting/public/{publicCode}
```

返回：

```json
{
  "code": 200,
  "msg": "操作成功",
  "data": {
    "publicCode": "mh_xxx",
    "meetingId": "156",
    "title": "管理员 与 赵今麦 · 2026-06-15 21:20",
    "status": "ACTIVE",
    "hostNickName": "管理员",
    "startedAt": "2026-06-15 21:20:00",
    "participantCount": 13,
    "loginRequiredActions": [
      "RTC_JOIN",
      "INTERACTION",
      "SCREEN_SHARE"
    ]
  }
}
```

状态处理：

- `ACTIVE`：显示“登录后加入会议”
- `CLOSING`：显示“会议关闭中”
- `CLOSED_SUCCESS` / `CLOSE_FAILED`：显示“会议已结束”

### 6.2 小程序快速登录

免登录。

```http
POST /auth/wechat/mini-login
Content-Type: application/json
```

请求：

```json
{
  "code": "wx.login 获取的 code",
  "publicCode": "mh_xxx"
}
```

返回：

```json
{
  "code": 200,
  "msg": "登录成功",
  "token": "系统JWT",
  "data": {
    "userId": "201",
    "userName": "wx_042719",
    "nickName": "微信用户",
    "meetingId": "156",
    "publicCode": "mh_xxx",
    "canJoinMeeting": true
  }
}
```

后端流程：

1. 校验 `code` 非空。
2. 请求微信 `jscode2session`：

```text
GET https://api.weixin.qq.com/sns/jscode2session
```

参数：

```text
appid={appid}
secret={secret}
js_code={code}
grant_type=authorization_code
```

3. 拿到 `openid`，可选拿到 `unionid`。
4. 查 `sys_user_wechat_bind`。
5. 如果已绑定，取系统用户。
6. 如果未绑定，自动创建轻量系统用户。
7. 写入绑定关系。
8. 构造 `LoginUser`，调用现有 `TokenService#createToken` 签发 JWT。
9. 如果传入 `publicCode`，返回对应会议进入信息。

### 6.3 PC 扫码票据

第二阶段。

创建票据：

```http
POST /auth/wechat/scan-ticket
```

请求：

```json
{
  "publicCode": "mh_xxx"
}
```

返回：

```json
{
  "code": 200,
  "data": {
    "ticket": "st_xxx",
    "qrUrl": "小程序码或二维码URL",
    "expireSeconds": 120
  }
}
```

轮询状态：

```http
GET /auth/wechat/scan-status?ticket=st_xxx
```

返回：

```json
{
  "code": 200,
  "data": {
    "status": "PENDING"
  }
}
```

确认后返回：

```json
{
  "code": 200,
  "data": {
    "status": "CONFIRMED",
    "token": "系统JWT",
    "meetingId": "156"
  }
}
```

## 7. 后端落点

### 7.1 配置项

`xiaohe-admin/src/main/resources/application.yml`

```yaml
wechat:
  mini-program:
    appid: ${WECHAT_MINI_APPID:}
    secret: ${WECHAT_MINI_SECRET:}
```

新增配置类：

```text
xiaohe-system/src/main/java/com/xiaohe/system/config/WechatProperties.java
```

### 7.2 Controller

建议放在 `xiaohe-admin`：

```text
xiaohe-admin/src/main/java/com/xiaohe/web/controller/auth/WechatAuthController.java
```

接口：

- `POST /auth/wechat/mini-login`
- `POST /auth/wechat/scan-ticket`
- `GET /auth/wechat/scan-status`

公开会议接口建议放在会议模块 Controller：

```text
xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/controller/CmsMeetingPublicController.java
```

接口：

- `GET /cms/meeting/public/{publicCode}`

### 7.3 Service

建议新增：

```text
xiaohe-system/src/main/java/com/xiaohe/system/service/IWechatAuthService.java
xiaohe-system/src/main/java/com/xiaohe/system/service/impl/WechatAuthServiceImpl.java
```

职责：

- 调微信接口换 `openid`
- 创建或查找系统用户
- 维护微信绑定关系
- 生成系统 JWT

会议公开查询放在 `xiaohe-cms`：

```text
xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/ICmsMeetingPublicService.java
xiaohe-cms/src/main/java/com/xiaohe/cms/meeting/service/impl/CmsMeetingPublicServiceImpl.java
```

### 7.4 Security 放行

修改：

```text
xiaohe-framework/src/main/java/com/xiaohe/framework/config/SecurityConfig.java
```

新增：

```java
.antMatchers(
    "/auth/wechat/mini-login",
    "/auth/wechat/scan-ticket",
    "/auth/wechat/scan-status",
    "/cms/meeting/public/**"
).permitAll()
```

保留现有需要登录的接口：

- `/cms/meeting/session/{meetingId}/rtc/token`
- `/cms/meeting/session/{meetingId}/interaction`
- `/cms/meeting/session/{meetingId}/screen-share/start`
- `/cms/meeting/session/{meetingId}/screen-share/stop`
- `/cms/meeting/session/{meetingId}/stop`

## 8. 系统用户创建规则

微信首次登录时自动创建系统用户：

```text
user_name = wx_{openid后8位}_{随机2位}
nick_name = 微信用户
password = 随机强密码，不对外展示
status = 0
del_flag = 0
```

角色建议：

- 新增普通会议用户角色：`meeting_user`
- 只给会议相关最小权限
- 不给后台管理菜单

如果当前权限体系短期不方便调整，MVP 可以：

- 创建用户
- 不分配后台菜单
- 会议接口只校验“是否已登录 + 是否允许加入会议”

## 9. 会议加入规则

登录后从公开链接进入会议时，需要决定是否自动加入参会人列表。

推荐规则：

1. 如果用户已在 `cms_meeting_participant` 中：
   - `PENDING`：点击加入后改为 `ACCEPTED`
   - `ACCEPTED`：直接进入
   - `DECLINED/LEFT`：可重新加入或提示主持人邀请

2. 如果用户不在参会人列表：
   - MVP：允许公开链接用户加入，自动插入 participant。
   - 安全增强：会议创建时增加 `allow_public_join`，只有开启时才允许。

建议增加字段：

```sql
alter table cms_meeting_session
    add column allow_public_join tinyint default 1 comment '是否允许公开链接登录后加入';
```

## 10. 前端改造

### 10.1 路由

新增公开会议路由，免登录：

```text
xiaoheDOM/src/views/meeting-public/index.vue
```

路由：

```ts
{
  path: '/meeting/public',
  name: 'MeetingPublic',
  component: () => import('@/views/meeting-public/index.vue'),
  meta: { requiresAuth: false },
}
```

当前 `whiteList` 需要加：

```ts
const whiteList = ['/login', '/NotFound', '/meeting/public'];
```

### 10.2 API

新增：

```text
xiaoheDOM/src/api/modules/meeting-public.ts
xiaoheDOM/src/api/modules/wechat-auth.ts
```

接口：

```ts
export function getPublicMeetingApi(publicCode: string) {
  return httpClient.get(`/cms/meeting/public/${publicCode}`);
}

export function wechatMiniLoginApi(data: {
  code: string;
  publicCode?: string;
}) {
  return httpClient.post('/auth/wechat/mini-login', data);
}
```

### 10.3 未登录交互按钮

公开会议页中所有需要登录的按钮统一调用：

```ts
function requireLogin(action: string) {
  const redirect = encodeURIComponent(
    `/meeting/public?code=${publicCode.value}&action=${action}`
  );
  router.push(`/login?redirect=${redirect}`);
}
```

微信环境下优先走微信快速登录。

### 10.4 登录成功回跳

登录页读取：

```text
redirect=/meeting/public?code=xxx&action=joinRtc
```

登录成功后跳回公开会议页。公开会议页检测已有 token 后：

1. 调公开会议接口展示信息。
2. 调登录态会议进入接口。
3. 如果 `action=joinRtc`，自动打开会议抽屉并获取 RTC token。

## 11. 小程序侧实现

页面路径：

```text
pages/meeting/join?code={publicCode}
```

核心逻辑：

```js
wx.login({
  success(res) {
    request({
      url: '/auth/wechat/mini-login',
      method: 'POST',
      data: {
        code: res.code,
        publicCode: options.code
      }
    })
  }
})
```

登录成功后：

- 保存系统 JWT。
- 进入会议页。
- 对发言、表情、共享屏幕继续调用现有后端接口。

## 12. 安全要求

1. `publicCode` 必须不可猜。
2. 公开接口不能返回 RTC token。
3. 公开接口不能返回完整手机号、账号名、内部用户 ID 等敏感信息。
4. 微信登录接口必须校验微信返回的 `openid`。
5. 系统 JWT 仍由现有 `TokenService` 签发和校验。
6. 会议互动接口保持登录鉴权。
7. 屏幕共享接口保持登录鉴权。
8. 结束会议接口保持主持人校验。
9. PC 扫码 `ticket` 必须短时有效，建议 2 分钟。
10. 小程序登录失败次数需要限流，避免刷微信接口。

## 13. 实施顺序

### 阶段一：公开会议页

1. `cms_meeting_session` 增加 `public_code`。
2. 创建会议时生成 `publicCode`。
3. 新增 `GET /cms/meeting/public/{publicCode}`。
4. Security 放行公开接口。
5. 前端新增 `/meeting/public` 免登录页面。
6. 会议邀请链接改成公开链接。

验收：

- 未登录打开公开链接不跳登录。
- 已结束会议显示已结束。
- 未登录不能获取 RTC token。

### 阶段二：小程序快速登录

1. 增加微信配置。
2. 新增 `sys_user_wechat_bind`。
3. 新增 `POST /auth/wechat/mini-login`。
4. 首次微信登录自动创建系统用户。
5. 签发系统 JWT。
6. 登录后按 `publicCode` 回到会议。

验收：

- 小程序 `wx.login` 后可拿系统 token。
- 重复登录命中同一系统用户。
- 登录后可发表情、加入语音、共享屏幕。

### 阶段三：PC 扫码登录

1. 新增扫码 ticket。
2. PC 页面展示小程序码。
3. 小程序扫码确认后写入 ticket。
4. PC 轮询拿 token。

验收：

- PC 未登录打开会议链接可扫码。
- 手机确认后 PC 自动进入会议。
- ticket 过期后不能登录。

## 14. 测试清单

### 后端单测

- `publicCode` 生成非空且唯一。
- 公开接口只返回白名单字段。
- 公开接口查询不存在 code 返回 404 或业务错误。
- `mini-login` 已绑定 openid 返回原用户。
- `mini-login` 未绑定 openid 创建新用户。
- 微信接口失败时返回明确错误。
- 未登录调用 RTC token 接口返回 401。
- 登录用户调用 RTC token 接口按会议状态校验。

### 前端测试

- `/meeting/public?code=xxx` 未登录可访问。
- 未登录点击“加入语音”进入登录引导。
- 登录后 redirect 回原会议。
- 已结束会议不展示加入按钮。
- 登录后互动按钮调用原会议接口。

### 联调测试

- 手机微信打开链接。
- 小程序登录后进入会议。
- PC 打开链接并扫码登录。
- 会议结束后公开链接不可加入。
- 同一个微信重复登录不会创建多个用户。

## 15. 环境变量

后端：

```env
WECHAT_MINI_APPID=小程序appid
WECHAT_MINI_SECRET=小程序secret
```

前端：

```env
VITE_WECHAT_MINI_ORIGINAL_ID=gh_xxx
VITE_WECHAT_MINI_PATH=pages/meeting/join
```

## 16. 外部文档

- 微信小程序登录 `code2Session`：`https://developers.weixin.qq.com/miniprogram/dev/OpenApiDoc/user-login/code2Session.html`
- 微信小程序 `wx.login`：`https://developers.weixin.qq.com/miniprogram/dev/api/open-api/login/wx.login.html`
- 微信网页授权：`https://developers.weixin.qq.com/doc/offiaccount/OA_Web_Apps/Wechat_webpage_authorization.html`

## 17. MVP 范围

MVP 只做：

- 公开会议链接
- 小程序微信快速登录
- 登录后进入会议
- 登录后才允许发言、表情、共享屏幕

暂不做：

- PC 网页微信开放平台扫码登录
- 复杂组织绑定
- 微信手机号授权
- 会议访客审批

这样可以最快把“打开会议链接后快速登录并加入会议”跑通。
