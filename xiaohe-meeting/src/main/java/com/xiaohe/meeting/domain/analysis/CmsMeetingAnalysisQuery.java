package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议分析查询条件。
 */
@Data
public class CmsMeetingAnalysisQuery
{
    /** 开始时间，格式：yyyy-MM-dd HH:mm:ss */
    private String beginTime;

    /** 结束时间，格式：yyyy-MM-dd HH:mm:ss */
    private String endTime;

    /** 会议状态 */
    private String status;

    /** 主持人用户ID */
    private Long hostUserId;
}
