package com.xiaohe.meeting.service.impl;

import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisOverview;
import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisQuery;
import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisSummary;
import com.xiaohe.meeting.domain.analysis.CmsMeetingNameValueItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingSpeakerItem;
import com.xiaohe.meeting.domain.analysis.CmsMeetingSummaryQualityItem;
import com.xiaohe.meeting.mapper.CmsMeetingAnalysisMapper;
import com.xiaohe.meeting.service.ICmsMeetingAnalysisService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 会议分析 Service 实现。
 */
@Service
public class CmsMeetingAnalysisServiceImpl implements ICmsMeetingAnalysisService
{
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private CmsMeetingAnalysisMapper meetingAnalysisMapper;

    @Override
    public CmsMeetingAnalysisOverview selectOverview(CmsMeetingAnalysisQuery query)
    {
        CmsMeetingAnalysisQuery actualQuery = normalizeQuery(query);
        CmsMeetingAnalysisSummary summary = meetingAnalysisMapper.selectSummary(actualQuery);
        fillDerivedMetrics(summary);

        List<CmsMeetingNameValueItem> statusDistribution = meetingAnalysisMapper.selectStatusDistribution(actualQuery);
        fillPercent(statusDistribution, summary == null ? 0L : summary.getMeetingCount());

        List<CmsMeetingNameValueItem> rtcQuality = meetingAnalysisMapper.selectRtcQuality(actualQuery);
        fillPercent(rtcQuality, totalValue(rtcQuality));

        List<CmsMeetingSpeakerItem> speakerTop = meetingAnalysisMapper.selectSpeakerTop(actualQuery);
        fillSpeakerPercent(speakerTop);

        CmsMeetingAnalysisOverview overview = new CmsMeetingAnalysisOverview();
        overview.setQuery(actualQuery);
        overview.setSummary(summary);
        overview.setMeetingTrend(meetingAnalysisMapper.selectMeetingTrend(actualQuery));
        overview.setStatusDistribution(statusDistribution);
        overview.setTimeHeatmap(meetingAnalysisMapper.selectTimeHeatmap(actualQuery));
        overview.setRtcQuality(rtcQuality);
        overview.setSpeakerTop(speakerTop);
        overview.setRiskMeetings(meetingAnalysisMapper.selectRiskMeetings(actualQuery));
        overview.setSummaryQuality(buildSummaryQuality(summary));
        return overview;
    }

    /** 规范化查询时间 */
    private CmsMeetingAnalysisQuery normalizeQuery(CmsMeetingAnalysisQuery query)
    {
        CmsMeetingAnalysisQuery actualQuery = query == null ? new CmsMeetingAnalysisQuery() : query;
        if (isBlank(actualQuery.getBeginTime()) && isBlank(actualQuery.getEndTime()))
        {
            LocalDateTime now = LocalDateTime.now();
            actualQuery.setBeginTime(now.minusDays(29).toLocalDate().atStartOfDay().format(DATE_TIME_FORMATTER));
            actualQuery.setEndTime(now.format(DATE_TIME_FORMATTER));
            return actualQuery;
        }
        actualQuery.setBeginTime(normalizeBeginTime(actualQuery.getBeginTime()));
        actualQuery.setEndTime(normalizeEndTime(actualQuery.getEndTime()));
        return actualQuery;
    }

    /** 补全开始时间 */
    private String normalizeBeginTime(String beginTime)
    {
        if (isBlank(beginTime))
        {
            return null;
        }
        String value = beginTime.trim();
        return value.length() == 10 ? value + " 00:00:00" : value;
    }

    /** 补全结束时间 */
    private String normalizeEndTime(String endTime)
    {
        if (isBlank(endTime))
        {
            return null;
        }
        String value = endTime.trim();
        return value.length() == 10 ? value + " 23:59:59" : value;
    }

    /** 填充概览衍生指标 */
    private void fillDerivedMetrics(CmsMeetingAnalysisSummary summary)
    {
        if (summary == null)
        {
            return;
        }
        fillDefaultSummary(summary);
        long meetingCount = defaultLong(summary.getMeetingCount());
        long closedCount = defaultLong(summary.getClosedSuccessCount()) + defaultLong(summary.getCloseFailedCount());
        long finalCompleteCount = Math.max(0L, closedCount - defaultLong(summary.getEmptyOrMissingSummaryCount()));
        summary.setAvgParticipantCount(divide(defaultLong(summary.getParticipantCount()), meetingCount));
        summary.setMergedTranscriptRate(percent(defaultLong(summary.getMergedTranscriptCount()), defaultLong(summary.getTranscriptCount())));
        summary.setStageSummaryCoverageRate(percent(defaultLong(summary.getStageSummaryMeetingCount()), meetingCount));
        summary.setFinalSummaryCompletenessRate(percent(finalCompleteCount, closedCount));
        summary.setSummaryGenerateRate(summary.getFinalSummaryCompletenessRate());
    }

    /** 填充数字默认值 */
    private void fillDefaultSummary(CmsMeetingAnalysisSummary summary)
    {
        summary.setMeetingCount(defaultLong(summary.getMeetingCount()));
        summary.setActiveCount(defaultLong(summary.getActiveCount()));
        summary.setClosingCount(defaultLong(summary.getClosingCount()));
        summary.setClosedSuccessCount(defaultLong(summary.getClosedSuccessCount()));
        summary.setCloseFailedCount(defaultLong(summary.getCloseFailedCount()));
        summary.setParticipantCount(defaultLong(summary.getParticipantCount()));
        summary.setAvgDurationMinutes(defaultDouble(summary.getAvgDurationMinutes()));
        summary.setLongMeetingCount(defaultLong(summary.getLongMeetingCount()));
        summary.setTranscriptCount(defaultLong(summary.getTranscriptCount()));
        summary.setMergedTranscriptCount(defaultLong(summary.getMergedTranscriptCount()));
        summary.setStageSummaryMeetingCount(defaultLong(summary.getStageSummaryMeetingCount()));
        summary.setEmptyOrMissingSummaryCount(defaultLong(summary.getEmptyOrMissingSummaryCount()));
    }

    /** 填充通用占比 */
    private void fillPercent(List<CmsMeetingNameValueItem> items, Long total)
    {
        long denominator = defaultLong(total);
        if (items == null)
        {
            return;
        }
        for (CmsMeetingNameValueItem item : items)
        {
            item.setPercent(percent(defaultLong(item.getValue()), denominator));
        }
    }

    /** 填充发言占比 */
    private void fillSpeakerPercent(List<CmsMeetingSpeakerItem> items)
    {
        if (items == null)
        {
            return;
        }
        long total = 0L;
        for (CmsMeetingSpeakerItem item : items)
        {
            total += defaultLong(item.getWordCount());
        }
        for (CmsMeetingSpeakerItem item : items)
        {
            item.setPercent(percent(defaultLong(item.getWordCount()), total));
        }
    }

    /** 构造纪要产出质量 */
    private List<CmsMeetingSummaryQualityItem> buildSummaryQuality(CmsMeetingAnalysisSummary summary)
    {
        List<CmsMeetingSummaryQualityItem> items = new ArrayList<>();
        if (summary == null)
        {
            return items;
        }
        items.add(summaryQuality("阶段总结覆盖", formatPercent(summary.getStageSummaryCoverageRate()),
                "阶段总结按 source_transcript_count 递增，重点观察长会议中是否持续生成。",
                summary.getStageSummaryCoverageRate() != null && summary.getStageSummaryCoverageRate() >= 80 ? "SUCCESS" : "WARN"));
        items.add(summaryQuality("最终纪要完整度", formatPercent(summary.getFinalSummaryCompletenessRate()),
                "已结束会议中存在 FINAL 总结或 final_summary 的会议占比。",
                summary.getFinalSummaryCompletenessRate() != null && summary.getFinalSummaryCompletenessRate() >= 90 ? "SUCCESS" : "WARN"));
        items.add(summaryQuality("待补发纪要", defaultLong(summary.getEmptyOrMissingSummaryCount()) + " 场",
                "关闭成功但最终纪要为空的会议可在列表中快速筛出。",
                defaultLong(summary.getEmptyOrMissingSummaryCount()) == 0 ? "SUCCESS" : "WARN"));
        return items;
    }

    /** 构造纪要质量项 */
    private CmsMeetingSummaryQualityItem summaryQuality(String title, String valueText, String description, String level)
    {
        CmsMeetingSummaryQualityItem item = new CmsMeetingSummaryQualityItem();
        item.setTitle(title);
        item.setValueText(valueText);
        item.setDescription(description);
        item.setLevel(level);
        return item;
    }

    /** 统计通用列表总数 */
    private Long totalValue(List<CmsMeetingNameValueItem> items)
    {
        long total = 0L;
        if (items == null)
        {
            return total;
        }
        for (CmsMeetingNameValueItem item : items)
        {
            total += defaultLong(item.getValue());
        }
        return total;
    }

    /** 百分比计算 */
    private Double percent(long numerator, long denominator)
    {
        if (denominator <= 0)
        {
            return 0D;
        }
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP).doubleValue();
    }

    /** 除法计算 */
    private Double divide(long numerator, long denominator)
    {
        if (denominator <= 0)
        {
            return 0D;
        }
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP).doubleValue();
    }

    /** 格式化百分比 */
    private String formatPercent(Double value)
    {
        return BigDecimal.valueOf(value == null ? 0D : value).stripTrailingZeros().toPlainString() + "%";
    }

    /** Long 默认值 */
    private long defaultLong(Long value)
    {
        return value == null ? 0L : value;
    }

    /** Double 默认值 */
    private Double defaultDouble(Double value)
    {
        return value == null ? 0D : value;
    }

    /** 空字符串判断 */
    private boolean isBlank(String value)
    {
        return value == null || value.trim().isEmpty();
    }
}
