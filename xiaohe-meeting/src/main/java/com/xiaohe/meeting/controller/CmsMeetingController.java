package com.xiaohe.meeting.controller;

import com.xiaohe.meeting.domain.bo.CmsMeetingCreateRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInteractionRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInviteRequest;
import com.xiaohe.meeting.service.ICmsMeetingService;
import com.xiaohe.common.core.controller.BaseController;
import com.xiaohe.common.core.domain.AjaxResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 会议业务 Controller
 *
 * 提供会议生命周期（创建/加入/离开/结束）、参会人管理、互动消息、
 * 音频上传转写、纪要补发、屏幕共享等 REST API。
 */
@RestController
@RequestMapping("/cms/meeting")
public class CmsMeetingController extends BaseController
{
    @Autowired
    private ICmsMeetingService meetingService;

    /** 生成会议链接
     * */
    @PostMapping("/generateMeetingLink")
    public AjaxResult generateMeetingLink(@RequestBody CmsMeetingCreateRequest cmsMeetingSession)
    {
        return meetingService.generateMeetingLink(cmsMeetingSession, getUserId(), getUsername());
    }

    /** 根据房间号查找当前进行中的房间 */
    @GetMapping("/public/room/{meetingCode}")
    public AjaxResult getMeetingByCode(@PathVariable("meetingCode") String meetingCode)
    {
        return meetingService.getMeetingByCode(meetingCode);
    }

    /** 通过房间号加入会议，需登录 */
    @PostMapping("/public/room/{meetingCode}/join")
    public AjaxResult enterTheRoomByCode(@PathVariable("meetingCode") String meetingCode)
    {
        return AjaxResult.success(meetingService.enterTheRoomByCode(meetingCode, getUserId(), getUsername()));
    }

    /** 创建会议 */
    @PostMapping("/session")
    public AjaxResult createMeeting(@RequestBody CmsMeetingCreateRequest request)
    {
        return AjaxResult.success(meetingService.createMeeting(request, getUserId(), getUsername()));
    }

    /** 获取当前用户进行中的会议 */
    @GetMapping("/session/current")
    public AjaxResult currentMeeting()
    {
        return AjaxResult.success(meetingService.getCurrentMeeting(getUserId()));
    }

    /** 获取待处理的会议邀请列表 */
    @GetMapping("/session/pending")
    public AjaxResult pendingMeetings()
    {
        return AjaxResult.success(meetingService.getPendingMeetings(getUserId()));
    }

    /** 接受会议邀请 */
    @PostMapping("/session/{meetingId}/accept")
    public AjaxResult acceptMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.acceptMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 拒绝会议邀请 */
    @PostMapping("/session/{meetingId}/decline")
    public AjaxResult declineMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.declineMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 邀请新成员（仅主持人） */
    @PostMapping("/session/{meetingId}/invite")
    public AjaxResult inviteParticipants(@PathVariable("meetingId") Long meetingId,
                                         @RequestBody CmsMeetingInviteRequest request)
    {
        return AjaxResult.success(meetingService.inviteParticipants(meetingId, request, getUserId(), getUsername()));
    }

    /** 发送互动消息（举手/表情/文字） */
    @PostMapping("/session/{meetingId}/interaction")
    public AjaxResult sendInteraction(@PathVariable("meetingId") Long meetingId,
                                      @RequestBody CmsMeetingInteractionRequest request)
    {
        return AjaxResult.success(meetingService.sendInteraction(meetingId, request, getUserId(), getUsername()));
    }

    /** 获取会议详情 */
    @GetMapping("/session/{meetingId}")
    public AjaxResult meetingDetail(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.getMeetingDetail(meetingId, getUserId()));
    }

    /** 离开会议（主持人离开=结束会议） */
    @PostMapping("/session/{meetingId}/leave")
    public AjaxResult leaveMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.leaveMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 断线重连处理 */
    @PostMapping("/session/{meetingId}/disconnect")
    public AjaxResult disconnectMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.disconnectMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 结束会议（主持人操作，写 CLOSING → 异步关闭） */
    @PostMapping("/session/{meetingId}/stop")
    public AjaxResult stopMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.stopMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 管理员强制解散会议 */
    @PreAuthorize("@ss.hasPermi('cms:meeting:list')")
    @PostMapping("/session/{meetingId}/dismiss")
    public AjaxResult dismissMeeting(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.dismissMeeting(meetingId, getUserId(), getUsername()));
    }

    /** 手动上传音频并转写 */
    @PostMapping("/session/{meetingId}/audio")
    public AjaxResult uploadAudio(@PathVariable("meetingId") Long meetingId,
                                  @RequestParam("file") MultipartFile file,
                                  @RequestParam(value = "speakerUserId", required = false) Long speakerUserId,
                                  @RequestParam(value = "speakerDisplayName", required = false) String speakerDisplayName,
                                  @RequestParam(value = "audioStartedAtMs", required = false) Long audioStartedAtMs,
                                  @RequestParam(value = "audioEndedAtMs", required = false) Long audioEndedAtMs) throws IOException
    {
        return AjaxResult.success(meetingService.uploadMeetingAudio(meetingId, file, speakerUserId, speakerDisplayName,
                audioStartedAtMs, audioEndedAtMs, getUserId(), getUsername()));
    }

    /** 重新发送最终纪要到钉钉 */
    @PostMapping("/session/{meetingId}/resend-final-summary")
    public AjaxResult resendFinalSummary(@PathVariable("meetingId") Long meetingId)
    {
        return AjaxResult.success(meetingService.resendFinalSummary(meetingId, getUserId(), getUsername()));
    }

    /** 开始屏幕共享 */
    @PostMapping("/session/{meetingId}/share/start")
    public AjaxResult startScreenShare(@PathVariable("meetingId") Long meetingId)
    {
        meetingService.startScreenShare(meetingId, getUserId(), getUsername());
        return AjaxResult.success();
    }


    /** 停止屏幕共享（共享者本人或主持人） */
    @PostMapping("/session/{meetingId}/share/stop")
    public AjaxResult stopScreenShare(@PathVariable("meetingId") Long meetingId)
    {
        meetingService.stopScreenShare(meetingId, getUserId(), getUsername());
        return AjaxResult.success();
    }

    /** 开启摄像头 */
    @PostMapping("/session/{meetingId}/camera/start")
    public AjaxResult startCamera(@PathVariable("meetingId") Long meetingId)
    {
        meetingService.startCamera(meetingId, getUserId(), getUsername());
        return AjaxResult.success();
    }

    /** 停止摄像头 */
    @PostMapping("/session/{meetingId}/camera/stop")
    public AjaxResult stopCamera(@PathVariable("meetingId") Long meetingId)
    {
        meetingService.stopCamera(meetingId, getUserId(), getUsername());
        return AjaxResult.success();
    }

}
