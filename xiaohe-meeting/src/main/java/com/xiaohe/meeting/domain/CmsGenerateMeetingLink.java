package com.xiaohe.meeting.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class CmsGenerateMeetingLink {
    /** 会议ID */
    private Long meetingId;

    /** 会议标题 */
    private String title;

    /** 会议公开访问码 */
    private String publicCode;

    /** 会议邀请链接 */
    private String link;

    /** RTC房间名称 */
    private String rtcRoomName;

    /** 会议状态 */
    private String status;

    /** 主持人昵称 */
    private String hostNickName;

    /** 预约会议开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledStartAt;

    /** 预约会议结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledEndAt;

    /** 进入次数 */
    private int roomEnteredCount;
}
