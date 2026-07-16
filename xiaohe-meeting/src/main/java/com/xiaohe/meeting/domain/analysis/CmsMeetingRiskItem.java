package com.xiaohe.meeting.domain.analysis;

import lombok.Data;

/**
 * 会议异常与关注列表项。
 */
@Data
public class CmsMeetingRiskItem
{
    /** 会议ID */
    private Long meetingId;

    /** 会议标题 */
    private String title;

    /** 主持人昵称 */
    private String hostNickName;

    /** 会议状态 */
    private String status;

    /** 参会人数 */
    private Long participantCount;

    /** 转写片段数 */
    private Long transcriptCount;

    /** 风险等级：INFO/WARN/DANGER/SUCCESS */
    private String riskLevel;

    /** 风险文案 */
    private String riskText;

    /** 最近时间 */
    private String lastTime;
}
