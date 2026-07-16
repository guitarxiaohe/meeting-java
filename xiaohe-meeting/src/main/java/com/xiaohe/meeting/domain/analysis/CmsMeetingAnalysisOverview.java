package com.xiaohe.meeting.domain.analysis;

import java.util.List;
import lombok.Data;

/**
 * 会议分析总览。
 */
@Data
public class CmsMeetingAnalysisOverview
{
    /** 查询条件 */
    private CmsMeetingAnalysisQuery query;

    /** 概览指标 */
    private CmsMeetingAnalysisSummary summary;

    /** 会议趋势 */
    private List<CmsMeetingTrendItem> meetingTrend;

    /** 状态分布 */
    private List<CmsMeetingNameValueItem> statusDistribution;

    /** 时段热力 */
    private List<CmsMeetingHeatmapItem> timeHeatmap;

    /** RTC与关闭质量 */
    private List<CmsMeetingNameValueItem> rtcQuality;

    /** 发言贡献排行 */
    private List<CmsMeetingSpeakerItem> speakerTop;

    /** 异常与高关注会议 */
    private List<CmsMeetingRiskItem> riskMeetings;

    /** 纪要产出质量 */
    private List<CmsMeetingSummaryQualityItem> summaryQuality;
}
