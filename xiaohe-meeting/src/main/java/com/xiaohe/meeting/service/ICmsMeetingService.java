package com.xiaohe.meeting.service;

import com.xiaohe.meeting.domain.CmsMeetingTranscript;
import com.xiaohe.meeting.domain.bo.CmsMeetingCreateRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInteractionRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInviteRequest;
import com.xiaohe.meeting.domain.vo.CmsMeetingDetailVo;
import com.xiaohe.meeting.domain.vo.CmsMeetingInteractionVo;
import com.xiaohe.meeting.domain.vo.CmsMeetingPendingVo;
import com.xiaohe.common.core.domain.AjaxResult;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * 会议核心业务接口
 *
 * 定义会议生命周期、参会人管理、互动消息、音频转写、AI 总结、屏幕共享等业务方法。
 */
public interface ICmsMeetingService
{

    /** 生成会议链接 */
      AjaxResult generateMeetingLink(CmsMeetingCreateRequest cmsMeetingSession,Long currentUserId, String currentUserName);
    /** 创建会议并邀请成员 */
    CmsMeetingDetailVo createMeeting(CmsMeetingCreateRequest request, Long currentUserId, String currentUserName);

    /** 获取当前用户进行中的会议 */
    CmsMeetingDetailVo getCurrentMeeting(Long currentUserId);

    /** 获取待处理的会议邀请列表 */
    List<CmsMeetingPendingVo> getPendingMeetings(Long currentUserId);

    /** 接受会议邀请 */
    CmsMeetingDetailVo acceptMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 拒绝会议邀请 */
    CmsMeetingDetailVo declineMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 邀请新成员（仅主持人） */
    CmsMeetingDetailVo inviteParticipants(Long meetingId, CmsMeetingInviteRequest request, Long currentUserId, String currentUserName);

    /** 发送互动消息（举手/表情/文字） */
    CmsMeetingInteractionVo sendInteraction(Long meetingId, CmsMeetingInteractionRequest request, Long currentUserId, String currentUserName);

    /** 获取会议详情 */
    CmsMeetingDetailVo getMeetingDetail(Long meetingId, Long currentUserId);

    /** 离开会议（主持人离开=结束会议） */
    CmsMeetingDetailVo leaveMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 断线重连处理（转移主持人或关闭会议） */
    CmsMeetingDetailVo disconnectMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 取消临时断线宽限期 */
    void clearPendingDisconnect(Long meetingId, Long currentUserId);

    /** 结束会议（主持人操作：写 CLOSING → 异步关闭流水线） */
    CmsMeetingDetailVo stopMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 管理员强制解散会议 */
    CmsMeetingDetailVo dismissMeeting(Long meetingId, Long currentUserId, String currentUserName);

    /** 系统自动完成会议关闭：生成纪要 → 写 CLOSED_SUCCESS → 推送 */
    CmsMeetingDetailVo finalizeMeetingBySystem(Long meetingId, String currentUserName);

    /** 手动上传音频并转写 */
    CmsMeetingTranscript uploadMeetingAudio(Long meetingId, MultipartFile file, Long speakerUserId, String speakerDisplayName,
                                            Long audioStartedAtMs, Long audioEndedAtMs, Long currentUserId, String currentUserName) throws IOException;

    /** 重新发送最终纪要到钉钉 */
    CmsMeetingDetailVo resendFinalSummary(Long meetingId, Long currentUserId, String currentUserName);

    /** 开始屏幕共享（单共享者并发控制） */
    void startScreenShare(Long meetingId, Long currentUserId, String currentUserName);

    /** 停止屏幕共享（共享者本人或主持人） */
    void stopScreenShare(Long meetingId, Long currentUserId, String currentUserName);

    /** 开始当前摄像头 */
    void startCamera(Long meetingId, Long currentUserId, String currentUserName);

    /** 停止当前摄像头  */
    void stopCamera(Long meetingId, Long currentUserId, String currentUserName);

    /** 根据房间号查找当前进行中的房间 */
    AjaxResult getMeetingByCode(String meetingCode);

    /** 通过房间号进入该房间 */
    CmsMeetingDetailVo enterTheRoomByCode(String meetingCode, Long currentUserId, String currentUserName);
}
