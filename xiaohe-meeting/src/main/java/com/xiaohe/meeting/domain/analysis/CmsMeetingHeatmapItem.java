package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议时段热力图表项。
 */
@Data
public class CmsMeetingHeatmapItem
{
    /** 星期标签 */
    private String weekDay;

    /** 小时标签 */
    private String hourLabel;

    /** 会议数量 */
    private Long value;
}
