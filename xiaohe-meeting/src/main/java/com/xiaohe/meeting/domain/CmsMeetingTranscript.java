package com.xiaohe.meeting.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.xiaohe.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;

/**
 * 会议转写明细实体
 *
 * 对应 cms_meeting_transcript 表，记录每条语音转写或互动消息。
 * sourceType 区分 RTC_PARTICIPANT（实时语音）和 MEETING_INTERACTION（互动）。
 * Fun-ASR 模式下通过 merged_segment_count 追踪同说话人合并次数。
 */
@Data
public class CmsMeetingTranscript extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键 */
    private Long id;

    /** 会议ID */
    private Long meetingId;

    /** 参会人ID */
    private Long participantId;

    /** 发言人用户ID */
    private Long userId;

    /** 展示姓名 */
    private String displayName;

    /** 转写内容 */
    private String transcriptText;

    /** 音频片段开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date audioStartedAt;

    /** 音频片段结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date audioEndedAt;

    /** RTC参与者身份 */
    private String participantIdentity;

    /** RTC轨道ID */
    private String rtcTrackId;

    /** 音频切片开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date chunkStartedAt;

    /** 音频切片结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date chunkEndedAt;

    /** 来源类型：RTC_PARTICIPANT / MEETING_INTERACTION */
    private String sourceType;

    /** 序列号 */
    private Integer sequenceNo;

    /** ASR服务商：fun-asr / mimo */
    private String asrProvider;

    /** 合并的语音片段数 */
    private Integer mergedSegmentCount;

    /** ASR会话ID */
    private String asrSessionId;
}
