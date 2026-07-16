package com.xiaohe.meeting.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;

/**
 * 待处理会议邀请返回 VO
 *
 * 用于前端展示待接受/拒绝的会议邀请列表。
 */
public class CmsMeetingPendingVo
{
    /** 会议ID */
    private Long meetingId;

    /** 会议标题 */
    private String title;

    /** 会议状态 */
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

    /** 邀请发送时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date inviteSentAt;

    /** 邀请状态：PENDING/ACCEPTED/DECLINED */
    private String inviteStatus;

    public Long getMeetingId()
    {
        return meetingId;
    }

    public void setMeetingId(Long meetingId)
    {
        this.meetingId = meetingId;
    }

    public String getTitle()
    {
        return title;
    }

    public void setTitle(String title)
    {
        this.title = title;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Long getHostUserId()
    {
        return hostUserId;
    }

    public void setHostUserId(Long hostUserId)
    {
        this.hostUserId = hostUserId;
    }

    public String getHostUserName()
    {
        return hostUserName;
    }

    public void setHostUserName(String hostUserName)
    {
        this.hostUserName = hostUserName;
    }

    public String getHostNickName()
    {
        return hostNickName;
    }

    public void setHostNickName(String hostNickName)
    {
        this.hostNickName = hostNickName;
    }

    public Date getStartedAt()
    {
        return startedAt;
    }

    public void setStartedAt(Date startedAt)
    {
        this.startedAt = startedAt;
    }

    public Date getInviteSentAt()
    {
        return inviteSentAt;
    }

    public void setInviteSentAt(Date inviteSentAt)
    {
        this.inviteSentAt = inviteSentAt;
    }

    public String getInviteStatus()
    {
        return inviteStatus;
    }

    public void setInviteStatus(String inviteStatus)
    {
        this.inviteStatus = inviteStatus;
    }
}
