package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议分析通用名称-数量图表项。
 */
@Data
public class CmsMeetingNameValueItem
{
    /** 名称 */
    private String name;

    /** 数量 */
    private Long value;

    /** 占比 */
    private Double percent;
}
