package com.xiaohe.common.core.domain;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * WebSocket消息模型
 *
 * @author xiaohe
 */
@Data
public class WsMessage implements Serializable
{
    private static final long serialVersionUID = 1L;
    /** 用户 id */
    private Long userId;
    /** 消息类型 notice/system/alert */
    private String type;

    /** 标题 */
    private String title;

    /** 正文 */
    private String text;

    /** 跳转路径 */
    private String path;

    /** 筛选参数 */
    private Map<String, String> params;

    /** 扩展数据 */
    private Object data;

    /** 在线用户快照 */
    private List<Long> userIds;
}
