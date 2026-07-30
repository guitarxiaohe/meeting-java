package com.xiaohe.meeting.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "meeting")
@Data
public class CmsMeetingProperties
{
    private Integer stageSummaryIntervalMinutes = 3;

    private String xiaomiApiKey;

    private String xiaomiChatUrl = "https://api.xiaomimimo.com/v1/chat/completions";

    private String xiaomiAsrModel = "mimo-v2.5-asr";

    private String xiaomiSummaryModel = "mimo-v2.5-pro";

    private String dingTalkWebhook;

    private String dingTalkSecret;

    /** LiveKit服务器地址 */
    private String livekitUrl = "wss://www.guitarxiaohe.top";

    /** LiveKit API Key */
    private String livekitApiKey = "1234";

    /** LiveKit API Secret */
    private String livekitApiSecret = "1234";

    /** RTC Worker地址 */
    private String rtcWorkerBaseUrl = "http://127.0.0.1:9009";

    /** RTC Worker内部令牌 */
    private String rtcWorkerInternalToken = "your_worker_token";

    /** 音频切片秒数 */
    private Integer audioChunkSeconds = 10;

    /** Worker VAD阈值 */
    private Double workerVadThreshold = 0.015;

    /** 异步关闭超时秒数 */
    private Integer closeTimeoutSeconds = 30;

    /** 无人在线自动关闭分钟数，<=0 表示关闭该能力 */
    private Integer idleCloseMinutes = 5;

}
