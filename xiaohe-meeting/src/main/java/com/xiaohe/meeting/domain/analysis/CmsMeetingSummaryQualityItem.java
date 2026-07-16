package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议纪要质量指标项。
 */
@Data
public class CmsMeetingSummaryQualityItem
{
    /** 指标标题 */
    private String title;

    /** 指标值文案 */
    private String valueText;

    /** 指标说明 */
    private String description;

    /** 等级：INFO/WARN/DANGER/SUCCESS */
    private String level;
}
