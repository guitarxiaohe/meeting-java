package com.xiaohe.meeting.support;

import com.xiaohe.meeting.domain.CmsGenerateMeetingLink;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.bo.CmsMeetingCreateRequest;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.utils.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 会议链接生成辅助逻辑。
 */
@Component
public class CmsMeetingLinkSupport
{
    /**
     * 校验创建会议请求的合法性。
     * <p>
     * 依次检查请求对象非空、标题非空、预约起止时间非空且逻辑合理，
     * 并确保会议时长不低于 30 分钟。任一项不满足即抛出 RuntimeException。
     *
     * @param request 会议创建请求
     * @throws RuntimeException 校验不通过时抛出，message 描述具体原因
     */
    public void validateGenerateMeetingLinkRequest(CmsMeetingCreateRequest request)
    {
        // 请求对象及标题校验
        if (request == null || StringUtils.isEmpty(request.getTitle()))
        {
            throw new RuntimeException("会议标题不能为空");
        }
        // 预约时间非空校验
        if (request.getScheduledStartAt() == null)
        {
            throw new RuntimeException("预约开始时间不能为空");
        }
        if (request.getScheduledEndAt() == null)
        {
            throw new RuntimeException("预约结束时间不能为空");
        }
        // 时间逻辑校验：开始时间必须早于结束时间
        if (!request.getScheduledStartAt().before(request.getScheduledEndAt()))
        {
            throw new RuntimeException("预约开始时间不能大于或等于结束时间");
        }
        // 时长下限校验：不低于 30 分钟
        long durationMs = request.getScheduledEndAt().getTime() - request.getScheduledStartAt().getTime();
        if (durationMs < 30 * 60 * 1000L)
        {
            throw new RuntimeException("会议时长不能少于30分钟");
        }
    }

    /**
     * 构建预约会议主记录。
     * <p>
     * 根据创建请求、主持人信息及当前上下文，组装一个新的 CmsMeetingSession 对象。
     * 此时尚未生成会议链接，link 字段设为空字符串，后续由 RTC 服务回填。
     *
     * @param request          会议创建请求（包含标题、预约时间、备注等）
     * @param host             会议主持人（系统用户对象，提供 userId / userName / nickName）
     * @param now              当前时间，同时作为创建时间和更新时间
     * @param currentUserName  当前操作用户名（createBy / updateBy）
     * @param status           会议初始状态（如 SCHEDULED）
     * @return 组装完成的会议记录对象（id / link / publicCode 等字段待后续回填）
     */
    public CmsMeetingSession buildScheduledMeetingSession(CmsMeetingCreateRequest request, SysUser host, Date now,
                                                          String currentUserName, String status)
    {
        CmsMeetingSession session = new CmsMeetingSession();
        // 会议基本信息
        session.setTitle(request.getTitle().trim());
        session.setStatus(status);
        session.setRemark(request.getRemark());
        // 主持人信息
        session.setHostUserId(host.getUserId());
        session.setHostUserName(host.getUserName());
        session.setHostNickName(host.getNickName());
        // 预约时间
        session.setScheduledStartAt(request.getScheduledStartAt());
        session.setScheduledEndAt(request.getScheduledEndAt());
        // 操作记录（当前时刻视为会议"开始创建"的时间）
        session.setStartedAt(now);
        session.setCreateTime(now);
        session.setUpdateTime(now);
        // 审计字段
        session.setCreateBy(currentUserName);
        session.setUpdateBy(currentUserName);
        // 链接占位：后续由 RTC 服务生成后回填
        session.setLink("");
        return session;
    }

    /**
     * 由会议记录构建返回给前端的会议链接结果对象。
     * <p>
     * 将 CmsMeetingSession 中的关键字段映射到 CmsGenerateMeetingLink，
     * 供接口响应使用。
     *
     * @param session 已持久化的会议记录（含 RTC 回填的 link / publicCode 等）
     * @return 前端可用的会议链接结果
     */
    public CmsGenerateMeetingLink buildGenerateMeetingLinkResult(CmsMeetingSession session)
    {
        CmsGenerateMeetingLink result = new CmsGenerateMeetingLink();
        // 会议标识
        result.setMeetingId(session.getId());
        result.setTitle(session.getTitle());
        result.setLink(session.getLink());
        // RTC 房间信息
        result.setPublicCode(session.getPublicCode());
        result.setRtcRoomName(session.getRtcRoomName());
        // 预约时间
        result.setScheduledStartAt(session.getScheduledStartAt());
        result.setScheduledEndAt(session.getScheduledEndAt());
        // 会议状态与会话统计
        result.setStatus(session.getStatus());
        result.setHostNickName(session.getHostNickName());
        result.setRoomEnteredCount(session.getRoomEnteredCount());
        return result;
    }
}
