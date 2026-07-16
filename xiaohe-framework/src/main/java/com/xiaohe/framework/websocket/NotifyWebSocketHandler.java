package com.xiaohe.framework.websocket;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.alibaba.fastjson.JSON;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.xiaohe.common.core.domain.WsMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * WebSocket消息处理器
 * 维护用户session映射，处理消息收发
 *
 * @author xiaohe
 */
@Component
public class NotifyWebSocketHandler extends TextWebSocketHandler
{
    private static final Logger log = LoggerFactory.getLogger(NotifyWebSocketHandler.class);

    /** userId → sessions 映射，同一账号可同时打开多个页面 */
    private static final ConcurrentHashMap<Long, Set<WebSocketSession>> SESSIONS = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session)
    {
        Long userId = (Long) session.getAttributes().get("userId");
        if (userId != null)
        {
            Set<WebSocketSession> sessions = SESSIONS.computeIfAbsent(userId, key -> ConcurrentHashMap.newKeySet());
            boolean wasOffline = sessions.isEmpty();
            sessions.add(session);
            log.info("WebSocket连接已建立: userId={}, sessionId={}", userId, session.getId());
            if (wasOffline)
            {
                broadcastOnlineUserSnapshot();
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status)
    {
        Long userId = (Long) session.getAttributes().get("userId");
        if (userId != null)
        {
            boolean removed = removeSession(userId, session);
            log.info("WebSocket连接已关闭: userId={}, status={}", userId, status);
            if (removed && !isOnline(userId))
            {
                broadcastOnlineUserSnapshot();
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message)
    {
        String payload = message.getPayload();
        if ("pong".equals(payload))
        {
            // 心跳回复，忽略
            return;
        }
        log.debug("收到WebSocket消息: {}", payload);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception)
    {
        log.error("WebSocket传输错误: sessionId={}", session.getId(), exception);
        Long userId = (Long) session.getAttributes().get("userId");
        if (userId != null)
        {
            boolean removed = removeSession(userId, session);
            if (removed && !isOnline(userId))
            {
                broadcastOnlineUserSnapshot();
            }
        }
    }

    /**
     * 推送消息给指定用户
     *
     * @param userId 用户ID
     * @param jsonMessage JSON格式消息
     * @return 是否发送成功
     */
    public boolean sendToUser(Long userId, String jsonMessage)
    {
        Set<WebSocketSession> sessions = SESSIONS.get(userId);
        if (sessions == null || sessions.isEmpty())
        {
            return false;
        }

        boolean sent = false;
        for (WebSocketSession session : sessions)
        {
            if (session != null && session.isOpen())
            {
                try
                {
                    synchronized (session)
                    {
                        session.sendMessage(new TextMessage(jsonMessage));
                    }
                    sent = true;
                }
                catch (IOException e)
                {
                    log.error("推送消息失败: userId={}", userId, e);
                    removeSession(userId, session);
                }
            }
            else
            {
                removeSession(userId, session);
            }
        }
        return sent;
    }

    /**
     * 广播消息给所有在线用户
     *
     * @param jsonMessage JSON格式消息
     */
    public void broadcast(String jsonMessage)
    {
        SESSIONS.forEach((userId, sessions) ->
        {
            sessions.forEach(session ->
            {
                if (session.isOpen())
                {
                    try
                    {
                        synchronized (session)
                        {
                            session.sendMessage(new TextMessage(jsonMessage));
                        }
                    }
                    catch (IOException e)
                    {
                        log.error("广播消息失败: userId={}", userId, e);
                        removeSession(userId, session);
                    }
                }
                else
                {
                    removeSession(userId, session);
                }
            });
        });
    }

    /**
     * 广播在线用户快照
     */
    public void broadcastOnlineUserSnapshot()
    {
        WsMessage msg = new WsMessage();
        msg.setType("presence_snapshot");
        msg.setUserIds(collectOnlineUserIds());
        broadcast(JSON.toJSONString(msg));
    }

    /**
     * 发送心跳ping
     */
    public void sendPing()
    {
        SESSIONS.forEach((userId, sessions) ->
        {
            sessions.forEach(session ->
            {
                if (session.isOpen())
                {
                    try
                    {
                        synchronized (session)
                        {
                            session.sendMessage(new TextMessage("ping"));
                        }
                    }
                    catch (IOException e)
                    {
                        log.warn("发送心跳失败: userId={}", userId, e);
                        removeSession(userId, session);
                    }
                }
                else
                {
                    removeSession(userId, session);
                }
            });
        });
    }

    /**
     * 获取在线用户数
     */
    public int getOnlineCount()
    {
        return SESSIONS.size();
    }

    /**
     * 判断用户是否在线
     */
    public boolean isOnline(Long userId)
    {
        Set<WebSocketSession> sessions = SESSIONS.get(userId);
        if (sessions == null || sessions.isEmpty())
        {
            return false;
        }
        return sessions.stream().anyMatch(session -> session != null && session.isOpen());
    }

    /**
     * 获取在线用户ID快照
     */
    public List<Long> collectOnlineUserIds()
    {
        List<Long> userIds = new ArrayList<Long>();
        SESSIONS.forEach((userId, sessions) ->
        {
            if (isOnline(userId))
            {
                userIds.add(userId);
            }
        });
        Collections.sort(userIds);
        return userIds;
    }

    private boolean removeSession(Long userId, WebSocketSession session)
    {
        Set<WebSocketSession> sessions = SESSIONS.get(userId);
        if (sessions == null)
        {
            return false;
        }
        boolean removed = sessions.remove(session);
        if (sessions.isEmpty())
        {
            SESSIONS.remove(userId, sessions);
        }
        return removed;
    }
}
