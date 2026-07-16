package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议发言贡献图表项。
 */
@Data
public class CmsMeetingSpeakerItem
{
    /** 发言人名称 */
    private String displayName;

    /** 转写片段数 */
    private Long transcriptCount;

    /** 发言字数 */
    private Long wordCount;

    /** 发言占比 */
    private Double percent;
}
