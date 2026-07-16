package com.xiaohe.meeting.mapper;

import com.xiaohe.meeting.domain.CmsMeetingParticipant;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.CmsMeetingSummary;
import com.xiaohe.meeting.domain.CmsMeetingTranscript;
import com.xiaohe.meeting.domain.vo.CmsMeetingPendingVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Date;

/**
 * 会议数据访问接口
 *
 * 定义会议 session / participant / transcript / summary 的 CRUD 操作
 * 以及与合并、屏幕共享相关的专用 SQL。
 */
public interface CmsMeetingMapper
{
    // ======================== 会议主表 ========================

    /** 插入会议 */
    int insertMeetingSession(CmsMeetingSession session);

    /** 更新会议 */
    int updateMeetingSession(CmsMeetingSession session);

    /** 按 ID 查询会议 */
    CmsMeetingSession selectMeetingSessionById(Long id);

    /** 统计活跃会议中指定 RTC 房间名的占用数 */
    int selectActiveMeetingCountByRtcRoomName(String rtcRoomName);

    /** 查询用户当前活跃会议 ID（ACTIVE + ACCEPTED） */
    Long selectCurrentMeetingIdByUserId(Long userId);

    /** 查询用户的待处理会议邀请列表 */
    List<CmsMeetingPendingVo> selectPendingMeetingListByUserId(Long userId);

    /** 通过房间号查询会议信息（进行中） */
    CmsMeetingSession selectMeetingByCode(String roomName);

    /** 查询无人在线且超过宽限时间的进行中会议 */
    List<CmsMeetingSession> selectIdleActiveMeetingSessions(@Param("idleBefore") Date idleBefore);



    // ======================== 屏幕共享 ========================

    /**
     * 尝试开始屏幕共享（CAS 原子操作）
     * 仅当 current_share_user_id IS NULL 且 status='ACTIVE' 时更新成功
     */
    int tryStartScreenShare(@Param("meetingId") Long meetingId, @Param("userId") Long userId,
                            @Param("identity") String identity, @Param("startedAt") java.util.Date startedAt,
                            @Param("updateBy") String updateBy, @Param("updateTime") java.util.Date updateTime);

    /**
     * 清除屏幕共享状态
     * 仅当 current_share_user_id 匹配时更新
     */
    int clearScreenShare(@Param("meetingId") Long meetingId, @Param("currentShareUserId") Long currentShareUserId,
                         @Param("updateBy") String updateBy, @Param("updateTime") java.util.Date updateTime);

    // ======================== 参会人管理 ========================

    /** 插入参会人 */
    int insertMeetingParticipant(CmsMeetingParticipant participant);

    /** 更新参会人 */
    int updateMeetingParticipant(CmsMeetingParticipant participant);

    /** 按会议和用户查询参会人 */
    CmsMeetingParticipant selectMeetingParticipantByMeetingIdAndUserId(@Param("meetingId") Long meetingId, @Param("userId") Long userId);

    /** 查询会议状态为'PENDING','ACCEPTED'参会人 */
    List<CmsMeetingParticipant> selectMeetingParticipantListByMeetingId(Long meetingId);

    /** 查询会议全体用户 ID */
    List<Long> selectMeetingUserIdsByMeetingId(Long meetingId);

    /** 查询会议已接受参会人的用户 ID 列表（用于 WebSocket 推送） */
    List<Long> selectAcceptedUserIdsByMeetingId(Long meetingId);

    // ======================== 转写管理 ========================

    /** 插入转写记录 */
    int insertMeetingTranscript(CmsMeetingTranscript transcript);

    /** 按会议查询全部转写 */
    List<CmsMeetingTranscript> selectMeetingTranscriptListByMeetingId(Long meetingId);

    /** 按会议统计转写条数 */
    Integer selectMeetingTranscriptCountByMeetingId(Long meetingId);

    /**
     * 查询同一参会人最近一条转写（用于同说话人合并）
     * 按 audio_ended_at 降序取最新一条。
     */
    CmsMeetingTranscript selectLatestTranscriptForMerge(@Param("meetingId") Long meetingId, @Param("participantId") Long participantId, @Param("sourceType") String sourceType);

    /**
     * 合并追加转写文本（同说话人连续发言）
     * 更新 transcript_text、audio_ended_at、merged_segment_count。
     */
    int mergeTranscriptText(@Param("id") Long id, @Param("appendedText") String appendedText, @Param("audioEndedAt") java.util.Date audioEndedAt);

    // ======================== 总结管理 ========================

    /** 插入会议总结 */
    int insertMeetingSummary(CmsMeetingSummary summary);

    /** 按会议查询全部总结 */
    List<CmsMeetingSummary> selectMeetingSummaryListByMeetingId(Long meetingId);

    /** 查询会议最近一条阶段总结 */
    CmsMeetingSummary selectLastStageMeetingSummaryByMeetingId(Long meetingId);

    /** 查询会议最终纪要 */
    CmsMeetingSummary selectFinalMeetingSummaryByMeetingId(Long meetingId);
}
