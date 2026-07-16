package com.xiaohe.meeting.utils;

import com.xiaohe.meeting.domain.CmsMeetingSession;

import javax.swing.text.BadLocationException;

public class MeetingUtils {

    /**
     * 校验会议时间是否有效（包含边界）
     * @param session 会议实体
     * @throws BadLocationException 如果未开始或已结束
     */
    public static String validateMeetingTime(CmsMeetingSession session)  {
        if (session == null) {
            return "会议不存在";
        }
//        Date start = session.getScheduledStartAt();
//        Date end = session.getScheduledEndAt();
//        if (start == null || end == null) {
//            return "会议时间未设置";
//
//
//        }
//
//        Date now = new Date();
//        // 当前时间早于开始时间
//        if (now.before(start)) {
//            return "会议还没开始";
//
//
//        }
//        // 当前时间晚于结束时间
//        if (now.after(end)) {
//            return "会议已结束";
//        }
        return "";
        // 否则时间有效，继续业务逻辑
    }
}
