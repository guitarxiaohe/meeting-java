package com.xiaohe.meeting.utils;

import com.xiaohe.meeting.domain.CmsGenerateMeetingLink;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.bo.CmsMeetingCreateRequest;
import com.xiaohe.meeting.mapper.CmsMeetingMapper;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.utils.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Date;

public class CmsMeetingUtils {

    private static final String STATUS_ACTIVE = "ACTIVE";

    @Autowired
    private CmsMeetingMapper meetingMapper;

    /** 校验生成会议链接请求 */
    private void validateGenerateMeetingLinkRequest(CmsMeetingCreateRequest request)
    {
        if (request == null || StringUtils.isEmpty(request.getTitle()))
        {
            throw new RuntimeException("会议标题不能为空");
        }
        if (request.getScheduledStartAt() == null)
        {
            throw new RuntimeException("预约开始时间不能为空");
        }
        if (request.getScheduledEndAt() == null)
        {
            throw new RuntimeException("预约结束时间不能为空");
        }
        if (!request.getScheduledStartAt().before(request.getScheduledEndAt()))
        {
            throw new RuntimeException("预约开始时间不能大于或等于结束时间");
        }
        long durationMs = request.getScheduledEndAt().getTime() - request.getScheduledStartAt().getTime();
        if (durationMs < 30 * 60 * 1000L)
        {
            throw new RuntimeException("会议时长不能少于30分钟");
        }
    }

    /** 创建预约会议主记录 */
    private CmsMeetingSession createScheduledMeetingSession(CmsMeetingCreateRequest request, SysUser host, Date now, String currentUserName)
    {
        CmsMeetingSession session = new CmsMeetingSession();
        session.setTitle(request.getTitle().trim());
        session.setStatus(STATUS_ACTIVE);
        session.setHostUserId(host.getUserId());
        session.setHostUserName(host.getUserName());
        session.setHostNickName(host.getNickName());
        session.setStartedAt(now);
        session.setRemark(request.getRemark());
        session.setScheduledStartAt(request.getScheduledStartAt());
        session.setScheduledEndAt(request.getScheduledEndAt());
        session.setLink("");
        session.setCreateBy(currentUserName);
        session.setCreateTime(now);
        session.setUpdateBy(currentUserName);
        session.setUpdateTime(now);
        meetingMapper.insertMeetingSession(session);
        return session;
    }

    /** 构建生成会议链接返回值 */
    private CmsGenerateMeetingLink buildGenerateMeetingLinkResult(CmsMeetingSession session)
    {
        CmsGenerateMeetingLink result = new CmsGenerateMeetingLink();
        result.setMeetingId(session.getId());
        result.setTitle(session.getTitle());
        result.setLink("paht");
        result.setPublicCode("0920930203");
        result.setScheduledStartAt(session.getScheduledStartAt());
        result.setScheduledEndAt(session.getScheduledEndAt());
        result.setStatus(session.getStatus());
        result.setHostNickName(session.getHostNickName());
        result.setRoomEnteredCount(session.getRoomEnteredCount());
        return result;
    }

}
