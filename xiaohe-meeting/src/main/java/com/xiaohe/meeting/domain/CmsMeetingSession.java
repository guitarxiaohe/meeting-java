package com.xiaohe.meeting.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.xiaohe.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;

/**
 * 会议主表实体
 *
 * 对应 cms_meeting_session 表，记录会议核心信息：标题、状态、主持人、
 * RTC 房间配置、关闭追踪、屏幕共享等字段。
 * 状态流转：ACTIVE → CLOSING → CLOSED_SUCCESS / CLOSE_FAILED
 */
@Data
public class CmsMeetingSession extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键 */
    private Long id;

    /** 会议标题 */
    private String title;

    /** 会议状态：ACTIVE/CLOSING/CLOSED_SUCCESS/CLOSE_FAILED (字典：cms_meeting_status)*/
    private String status;

    /** 主持人用户ID */
    private Long hostUserId;

    /** 主持人账号 */
    private String hostUserName;

    /** 主持人昵称 */
    private String hostNickName;

    /** 会议开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date startedAt;

    /** 会议结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date endedAt;

    /** 预约会议开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledStartAt;

    /** 预约会议结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledEndAt;

    /** 公开访问码 */
    private String publicCode;

    /** 进入次数 */
    private int roomEnteredCount;

    /** 邀请链接 */
    private String link;


    /** 最近阶段总结时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastStageSummaryAt;

    /** 最终纪要 */
    private String finalSummary;

    /** 最近错误信息 */
    private String lastError;

    /** RTC房间名称 */
    private String rtcRoomName;

    /** RTC状态：INIT/RUNNING/STOPPED/FAILED */
    private String rtcStatus;

    /** RTC开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date rtcStartedAt;

    /** RTC结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date rtcStoppedAt;

    /** Worker身份标识 */
    private String rtcWorkerIdentity;

    /** Worker最后心跳时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date rtcLastHeartbeatAt;

    /** 音频切片秒数 */
    private Integer audioChunkSeconds;

    /** 关闭流程开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date closingStartedAt;

    /** 会议关闭完成时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date closedAt;

    /** 关闭请求人 */
    private String closeRequestedBy;

    /** 关闭结果：CLOSED_SUCCESS/CLOSE_FAILED */
    private String closeResult;

    /** 关闭链路追踪ID */
    private String closeTraceId;

    /** 当前共享屏幕用户ID */
    private Long currentShareUserId;

    /** 当前共享屏幕参与者标识 */
    private String currentShareIdentity;

    /** 开启摄像头的人们 */
    private String cameraUserIds;

    /** 当前屏幕共享开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date currentShareStartedAt;
}
