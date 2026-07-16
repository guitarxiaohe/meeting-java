package com.xiaohe.meeting.domain.vo;

import com.xiaohe.meeting.domain.CmsMeetingParticipant;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.CmsMeetingSummary;
import com.xiaohe.meeting.domain.CmsMeetingTranscript;

import java.util.List;

/**
 * 会议详情返回 VO
 *
 * 聚合 session（会议主信息）、participants（参会人列表）、
 * transcripts（转写列表）、summaries（总结列表）四个维度。
 */
public class CmsMeetingDetailVo
{
    /** 会议主信息 */
    private CmsMeetingSession session;

    /** 参会人列表 */
    private List<CmsMeetingParticipant> participants;

    /** 转写列表 */
    private List<CmsMeetingTranscript> transcripts;

    /** 总结列表 */
    private List<CmsMeetingSummary> summaries;

    /** 当前请求用户ID（用于前端判断角色） */
    private Long currentUserId;

    /** 获取会议主信息 */
    public CmsMeetingSession getSession()
    {
        return session;
    }

    /** 设置会议主信息 */
    public void setSession(CmsMeetingSession session)
    {
        this.session = session;
    }

    /** 获取参会人列表 */
    public List<CmsMeetingParticipant> getParticipants()
    {
        return participants;
    }

    /** 设置参会人列表 */
    public void setParticipants(List<CmsMeetingParticipant> participants)
    {
        this.participants = participants;
    }

    /** 获取转写列表 */
    public List<CmsMeetingTranscript> getTranscripts()
    {
        return transcripts;
    }

    /** 设置转写列表 */
    public void setTranscripts(List<CmsMeetingTranscript> transcripts)
    {
        this.transcripts = transcripts;
    }

    /** 获取总结列表 */
    public List<CmsMeetingSummary> getSummaries()
    {
        return summaries;
    }

    /** 设置总结列表 */
    public void setSummaries(List<CmsMeetingSummary> summaries)
    {
        this.summaries = summaries;
    }

    /** 获取当前请求用户 ID（用于前端判断角色） */
    public Long getCurrentUserId()
    {
        return currentUserId;
    }

    /** 设置当前请求用户 ID */
    public void setCurrentUserId(Long currentUserId)
    {
        this.currentUserId = currentUserId;
    }
}
