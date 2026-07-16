# Meeting RTC Worker

会议 RTC Worker，负责加入 LiveKit 房间、订阅参会人音轨、按 participant 切片、上传音频给 Java 后端。

## 功能特性

- 接收 start/stop 命令
- 加入指定 LiveKit 房间
- 订阅所有 participant 独立音轨
- 为每个 participant 维护独立 buffer
- 检测语音活动（VAD）
- 达到指定时长生成 chunk
- 仅在有语音活动时上传 chunk

## 安装依赖

```bash
cd xiaohe-worker
pip install -r requirements.txt
```

## 配置

复制 `.env.example` 到 `.env` 并修改配置：

```bash
cp .env.example .env
```

主要配置项：

- `WORKER_PORT`: Worker 监听端口（默认 9009）
- `WORKER_INTERNAL_TOKEN`: 内部通信令牌
- `JAVA_BACKEND_URL`: Java 后端地址
- `VAD_THRESHOLD`: 语音活动检测阈值
- `AUDIO_CHUNK_SECONDS`: 音频切片时长（秒）

## 启动

```bash
python run.py
```

## API 接口

### 健康检查

```
GET /health
```

### 启动会议

```
POST /internal/meetings/start
Authorization: Bearer <token>

{
  "meetingId": 123,
  "roomName": "meeting-123",
  "livekitUrl": "wss://your-livekit-host",
  "workerToken": "xxx"
}
```

### 停止会议

```
POST /internal/meetings/stop
Authorization: Bearer <token>

{
  "meetingId": 123
}
```

## 工作流程

1. Java 后端调用 `/internal/meetings/start` 启动 Worker
2. Worker 连接 LiveKit 房间
3. Worker 订阅所有参会人的音频轨道
4. 为每个参会人维护独立的音频缓冲区
5. 检测语音活动（VAD）
6. 达到指定时长且有语音活动时，上传音频片段到 Java 后端
7. Java 后端调用 ASR 进行转写
8. 会议结束时，Java 后端调用 `/internal/meetings/stop` 停止 Worker

## 目录结构

```
xiaohe-worker/
  app/
    main.py              # 主入口
    config.py            # 配置
    server.py            # HTTP 服务器
    models.py            # 数据模型
    livekit_runner.py    # LiveKit 连接器
    participant_stream.py # 参与者音频流处理器
    vad.py               # 语音活动检测
    chunk_uploader.py    # 音频片段上传器
  requirements.txt       # 依赖
  .env                   # 配置文件
  run.py                 # 启动脚本
  README.md              # 文档
```
