package com.xiaohe.meeting.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;

/**
 * 会议互动返回 VO
 *
 * 举手/表情/文字互动消息，通过 WebSocket 推送到前端展示为互动气泡。
 */
public class CmsMeetingInteractionVo
{
    /** 会议ID */
    private Long meetingId;

    /** 互动发送者用户ID */
    private Long userId;

    /** 互动发送者显示名 */
    private String displayName;

    /** 互动类型：HAND/EMOJI/TEXT */
    private String interactionType;

    /** 互动内容 */
    private String content;

    /** 转为转写记录的文本（如"举手发言。"） */
    private String transcriptText;

    /** 互动创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createdAt;

    public Long getMeetingId()
    {
        return meetingId;
    }

    public void setMeetingId(Long meetingId)
    {
        this.meetingId = meetingId;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public String getDisplayName()
    {
        return displayName;
    }

    public void setDisplayName(String displayName)
    {
        this.displayName = displayName;
    }

    public String getInteractionType()
    {
        return interactionType;
    }

    public void setInteractionType(String interactionType)
    {
        this.interactionType = interactionType;
    }

    public String getContent()
    {
        return content;
    }

    public void setContent(String content)
    {
        this.content = content;
    }

    public String getTranscriptText()
    {
        return transcriptText;
    }

    public void setTranscriptText(String transcriptText)
    {
        this.transcriptText = transcriptText;
    }

    public Date getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt)
    {
        this.createdAt = createdAt;
    }
}
