package com.xiaohe.meeting.domain;

import com.xiaohe.common.core.domain.BaseEntity;
import lombok.Data;

/**
 * 会议总结实体
 *
 * 对应 cms_meeting_summary 表。
 * summaryType: STAGE（阶段总结）/ FINAL（最终纪要）
 */
@Data
public class CmsMeetingSummary extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键 */
    private Long id;

    /** 会议ID */
    private Long meetingId;

    /** 总结类型：STAGE / FINAL */
    private String summaryType;

    /** 阶段序号（最终纪要为 1） */
    private Integer summaryIndex;

    /** 总结内容 */
    private String summaryText;

    /** 生成时对应的转写条数 */
    private Integer sourceTranscriptCount;
}
