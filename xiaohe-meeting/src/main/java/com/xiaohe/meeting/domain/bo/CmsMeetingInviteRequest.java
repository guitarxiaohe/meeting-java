package com.xiaohe.meeting.domain.bo;

import java.util.List;

/**
 * 邀请参会人请求参数
 */
public class CmsMeetingInviteRequest
{
    /** 待邀请的用户ID列表 */
    private List<Long> inviteUserIds;

    public List<Long> getInviteUserIds()
    {
        return inviteUserIds;
    }

    public void setInviteUserIds(List<Long> inviteUserIds)
    {
        this.inviteUserIds = inviteUserIds;
    }
}
