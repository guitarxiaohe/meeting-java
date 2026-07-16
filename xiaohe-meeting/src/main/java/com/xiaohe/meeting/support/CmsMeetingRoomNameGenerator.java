package com.xiaohe.meeting.support;

import com.xiaohe.meeting.mapper.CmsMeetingMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Random;

/**
 * RTC 会议房间名生成器。
 */
@Component
public class CmsMeetingRoomNameGenerator
{
    /** 随机房间号最大重试次数 */
    private static final int ROOM_NAME_MAX_RETRY = 20;

    @Autowired
    private CmsMeetingMapper meetingMapper;

    /** 生成 meeting-000000 到 meeting-999999 格式的未占用 RTC 房间名 */
    public String generateAvailableRtcRoomName()
    {
        for (int i = 0; i < ROOM_NAME_MAX_RETRY; i++)
        {
            String roomName = String.format("%06d", new Random().nextInt(1000000));
            if (meetingMapper.selectActiveMeetingCountByRtcRoomName(roomName) <= 0)
            {
                return roomName;
            }
        }
        throw new RuntimeException("生成会议房间号失败，请稍后重试");
    }


}


