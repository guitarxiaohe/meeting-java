package com.xiaohe.meeting.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "meeting")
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
    private String livekitUrl;

    /** LiveKit API Key */
    private String livekitApiKey;

    /** LiveKit API Secret */
    private String livekitApiSecret;

    /** RTC Worker地址 */
    private String rtcWorkerBaseUrl = "http://127.0.0.1:9009";

    /** RTC Worker内部令牌 */
    private String rtcWorkerInternalToken;

    /** 音频切片秒数 */
    private Integer audioChunkSeconds = 10;

    /** Worker VAD阈值 */
    private Double workerVadThreshold = 0.015;

    /** 异步关闭超时秒数 */
    private Integer closeTimeoutSeconds = 30;

    /** 无人在线自动关闭分钟数，<=0 表示关闭该能力 */
    private Integer idleCloseMinutes = 5;

    public Integer getStageSummaryIntervalMinutes()
    {
        return stageSummaryIntervalMinutes;
    }

    public void setStageSummaryIntervalMinutes(Integer stageSummaryIntervalMinutes)
    {
        this.stageSummaryIntervalMinutes = stageSummaryIntervalMinutes;
    }

    public String getXiaomiApiKey()
    {
        return xiaomiApiKey;
    }

    public void setXiaomiApiKey(String xiaomiApiKey)
    {
        this.xiaomiApiKey = xiaomiApiKey;
    }

    public String getXiaomiChatUrl()
    {
        return xiaomiChatUrl;
    }

    public void setXiaomiChatUrl(String xiaomiChatUrl)
    {
        this.xiaomiChatUrl = xiaomiChatUrl;
    }

    public String getXiaomiAsrModel()
    {
        return xiaomiAsrModel;
    }

    public void setXiaomiAsrModel(String xiaomiAsrModel)
    {
        this.xiaomiAsrModel = xiaomiAsrModel;
    }

    public String getXiaomiSummaryModel()
    {
        return xiaomiSummaryModel;
    }

    public void setXiaomiSummaryModel(String xiaomiSummaryModel)
    {
        this.xiaomiSummaryModel = xiaomiSummaryModel;
    }

    public String getDingTalkWebhook()
    {
        return dingTalkWebhook;
    }

    public void setDingTalkWebhook(String dingTalkWebhook)
    {
        this.dingTalkWebhook = dingTalkWebhook;
    }

    public String getDingTalkSecret()
    {
        return dingTalkSecret;
    }

    public void setDingTalkSecret(String dingTalkSecret)
    {
        this.dingTalkSecret = dingTalkSecret;
    }

    public String getLivekitUrl()
    {
        return livekitUrl;
    }

    public void setLivekitUrl(String livekitUrl)
    {
        this.livekitUrl = livekitUrl;
    }

    public String getLivekitApiKey()
    {
        return livekitApiKey;
    }

    public void setLivekitApiKey(String livekitApiKey)
    {
        this.livekitApiKey = livekitApiKey;
    }

    public String getLivekitApiSecret()
    {
        return livekitApiSecret;
    }

    public void setLivekitApiSecret(String livekitApiSecret)
    {
        this.livekitApiSecret = livekitApiSecret;
    }

    public String getRtcWorkerBaseUrl()
    {
        return rtcWorkerBaseUrl;
    }

    public void setRtcWorkerBaseUrl(String rtcWorkerBaseUrl)
    {
        this.rtcWorkerBaseUrl = rtcWorkerBaseUrl;
    }

    public String getRtcWorkerInternalToken()
    {
        return rtcWorkerInternalToken;
    }

    public void setRtcWorkerInternalToken(String rtcWorkerInternalToken)
    {
        this.rtcWorkerInternalToken = rtcWorkerInternalToken;
    }

    public Integer getAudioChunkSeconds()
    {
        return audioChunkSeconds;
    }

    public void setAudioChunkSeconds(Integer audioChunkSeconds)
    {
        this.audioChunkSeconds = audioChunkSeconds;
    }

    public Double getWorkerVadThreshold()
    {
        return workerVadThreshold;
    }

    public void setWorkerVadThreshold(Double workerVadThreshold)
    {
        this.workerVadThreshold = workerVadThreshold;
    }

    public Integer getCloseTimeoutSeconds()
    {
        return closeTimeoutSeconds;
    }

    public void setCloseTimeoutSeconds(Integer closeTimeoutSeconds)
    {
        this.closeTimeoutSeconds = closeTimeoutSeconds;
    }

    public Integer getIdleCloseMinutes()
    {
        return idleCloseMinutes;
    }

    public void setIdleCloseMinutes(Integer idleCloseMinutes)
    {
        this.idleCloseMinutes = idleCloseMinutes;
    }
}
