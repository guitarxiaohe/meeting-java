package com.xiaohe.meeting.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.xiaohe.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;

/**
 * 会议参会人实体
 *
 * 对应 cms_meeting_participant 表。
 * 邀请状态流转：PENDING → ACCEPTED / DECLINED / LEFT
 */
@Data
public class CmsMeetingParticipant extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键 */
    private Long id;

    /** 会议ID */
    private Long meetingId;

    /** 冗余会议标题（与会话表同步） */
    private String meetingTitle;

    /** 用户ID */
    private Long userId;

    /** 头像 */
    private String avatar;

    /** 性别 */
    private String sex;

    /** 部门名称 */
    private String deptName;

    /** 部门ID */
    private Long deptId;

    /** 用户账号 */
    private String userName;

    /** 用户昵称 */
    private String nickName;

    /** 是否主持人：0=否 1=是 */
    private Integer isHost;

    /** 邀请状态：PENDING/ACCEPTED/DECLINED/LEFT （字典类型：cms_invite_status） */
    private String inviteStatus;

    /** 邀请发送时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date inviteSentAt;

    /** 接受邀请时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date acceptedAt;

    /** 离开时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date leftAt;
}
