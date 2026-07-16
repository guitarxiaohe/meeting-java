package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议趋势图表项。
 */
@Data
public class CmsMeetingTrendItem
{
    /** 日期 */
    private String statDate;

    /** 会议数 */
    private Long meetingCount;

    /** 入会人次 */
    private Long participantCount;
}
