package com.xiaohe.meeting.mapper;

import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisQuery;
import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisSummary;
import com.xiaohe.meeting.domain.analysis.CmsMeetingHeatmapItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingNameValueItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingRiskItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingSpeakerItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingTrendItem;
import java.util.List;

/**
 * 会议分析数据访问接口。
 */
public interface CmsMeetingAnalysisMapper
{
    /** 查询概览指标 */
    CmsMeetingAnalysisSummary selectSummary(CmsMeetingAnalysisQuery query);

    /** 查询会议趋势 */
    List<CmsMeetingTrendItem> selectMeetingTrend(CmsMeetingAnalysisQuery query);

    /** 查询状态分布 */
    List<CmsMeetingNameValueItem> selectStatusDistribution(CmsMeetingAnalysisQuery query);

    /** 查询时段热力 */
    List<CmsMeetingHeatmapItem> selectTimeHeatmap(CmsMeetingAnalysisQuery query);

    /** 查询RTC与关闭质量 */
    List<CmsMeetingNameValueItem> selectRtcQuality(CmsMeetingAnalysisQuery query);

    /** 查询发言贡献排行 */
    List<CmsMeetingSpeakerItem> selectSpeakerTop(CmsMeetingAnalysisQuery query);

    /** 查询异常与高关注会议 */
    List<CmsMeetingRiskItem> selectRiskMeetings(CmsMeetingAnalysisQuery query);
}
