package com.xiaohe.meeting.domain.bo;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;
import java.util.List;

/**
 * 创建会议请求参数
 */
public class CmsMeetingCreateRequest
{
    /** 会议标题 */
    private String title;

    /** 备注 */
    private String remark;

    /** 待邀请的用户ID列表 */
    private List<Long> inviteUserIds;

    /** 预约开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledStartAt;

    /** 预约结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date scheduledEndAt;

    public String getTitle()
    {
        return title;
    }

    public void setTitle(String title)
    {
        this.title = title;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
    }

    public List<Long> getInviteUserIds()
    {
        return inviteUserIds;
    }

    public void setInviteUserIds(List<Long> inviteUserIds)
    {
        this.inviteUserIds = inviteUserIds;
    }

    public Date getScheduledStartAt()
    {
        return scheduledStartAt;
    }

    public void setScheduledStartAt(Date scheduledStartAt)
    {
        this.scheduledStartAt = scheduledStartAt;
    }

    public Date getScheduledEndAt()
    {
        return scheduledEndAt;
    }

    public void setScheduledEndAt(Date scheduledEndAt)
    {
        this.scheduledEndAt = scheduledEndAt;
    }
}
