package com.xiaohe.meeting.domain.bo;

/**
 * 发送会议互动请求参数
 */
public class CmsMeetingInteractionRequest
{
    /** 互动类型：HAND（举手）/ EMOJI（表情）/ TEXT（文字） */
    private String interactionType;

    /** 互动内容（表情字符或文字消息） */
    private String content;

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
}
