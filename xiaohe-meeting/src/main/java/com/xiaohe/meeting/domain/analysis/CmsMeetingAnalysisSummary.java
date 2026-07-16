package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议分析概览指标。
 */
@Data
public class CmsMeetingAnalysisSummary
{
    /** 会议总数 */
    private Long meetingCount;

    /** 进行中会议数 */
    private Long activeCount;

    /** 关闭中会议数 */
    private Long closingCount;

    /** 关闭成功会议数 */
    private Long closedSuccessCount;

    /** 关闭失败会议数 */
    private Long closeFailedCount;

    /** 入会人次 */
    private Long participantCount;

    /** 平均每场参会人数 */
    private Double avgParticipantCount;

    /** 平均会议时长（分钟） */
    private Double avgDurationMinutes;

    /** 超长会议数 */
    private Long longMeetingCount;

    /** 转写片段数 */
    private Long transcriptCount;

    /** 合并转写片段数 */
    private Long mergedTranscriptCount;

    /** 合并片段率 */
    private Double mergedTranscriptRate;

    /** 存在阶段总结的会议数 */
    private Long stageSummaryMeetingCount;

    /** 阶段总结覆盖率 */
    private Double stageSummaryCoverageRate;

    /** 最终纪要完整度 */
    private Double finalSummaryCompletenessRate;

    /** 纪要生成率 */
    private Double summaryGenerateRate;

    /** 空纪要或缺失纪要会议数 */
    private Long emptyOrMissingSummaryCount;
}
