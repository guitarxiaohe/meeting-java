package com.xiaohe.meeting.service;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/**
 * 会议RTC服务接口
 */
public interface ICmsMeetingRtcService
{
    /**
     * 获取RTC Token
     */
    Map<String, Object> generateRtcToken(Long meetingId, Long userId);

    /**
     * 启动RTC Worker
     */
    void startRtcWorker(Long meetingId, Long userId);

    /**
     * 确保RTC Worker已启动
     */
    void ensureRtcWorkerStarted(Long meetingId, String operatorName);

    /**
     * 停止RTC Worker
     */
    void stopRtcWorker(Long meetingId, Long userId);

    /**
     * 处理Worker上传的音频片段
     */
    void processAudioChunk(Long meetingId, MultipartFile file, String participantIdentity, Long speakerUserId,
                           String speakerDisplayName, String rtcTrackId, Long audioStartedAtMs,
                           Long audioEndedAtMs, Integer sequenceNo) throws IOException;

    /**
     * Worker启动回调
     */
    void workerStarted(Long meetingId, Map<String, Object> data);

    /**
     * Worker停止回调
     */
    void workerStopped(Long meetingId, Map<String, Object> data);

    /**
     * Worker心跳
     */
    void workerHeartbeat(Long meetingId, Map<String, Object> data);

    /**
     * 接收 Worker 流式转写结果
     * @param meetingId 会议 ID
     * @param participantIdentity 参与者身份标识
     * @param speakerDisplayName 发言人显示名
     * @param speakerUserId 用户 ID
     * @param audioStartedAtMs 音频起始时间戳（毫秒）
     * @param audioEndedAtMs 音频结束时间戳（毫秒）
     * @param sequenceNo 序列号
     * @param transcriptText 转写文本
     * @param status 状态 'partial' 或 'final'
     */
    void receiveTranscript(Long meetingId, String participantIdentity, String speakerDisplayName,
                           Long speakerUserId, Long audioStartedAtMs, Long audioEndedAtMs,
                           Integer sequenceNo, String transcriptText, String status);
}
