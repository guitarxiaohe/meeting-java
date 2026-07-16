package com.xiaohe.meeting.controller;

import com.xiaohe.meeting.config.CmsMeetingProperties;
import com.xiaohe.meeting.service.ICmsMeetingRtcService;
import com.xiaohe.common.core.controller.BaseController;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.common.utils.SecurityUtils;
import com.xiaohe.common.utils.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 会议 RTC Controller
 *
 * 提供 LiveKit Token 签发、Worker 生命周期回调、音频分片上传、
 * 流式转写接收等 Worker 专用的内部 REST API。
 * 所有 Worker 接口均通过 verifyWorkerAuthorization 校验内部令牌。
 */
@RestController
@RequestMapping("/cms/meeting/session/{meetingId}/rtc")
public class CmsMeetingRtcController extends BaseController
{
    @Autowired
    private ICmsMeetingRtcService meetingRtcService;

    @Autowired
    private CmsMeetingProperties meetingProperties;

    /** 获取 LiveKit RTC Token（参会人调用） */
    @PostMapping("/token")
    public AjaxResult getToken(@PathVariable Long meetingId)
    {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> result = meetingRtcService.generateRtcToken(meetingId, userId);
        return AjaxResult.success(result);
    }

    /** 启动 RTC Worker（主持人调用） */
    @PostMapping("/start")
    public AjaxResult start(@PathVariable Long meetingId)
    {
        Long userId = SecurityUtils.getUserId();
        meetingRtcService.startRtcWorker(meetingId, userId);
        return AjaxResult.success();
    }

    /** 停止 RTC Worker（主持人调用） */
    @PostMapping("/stop")
    public AjaxResult stop(@PathVariable Long meetingId)
    {
        Long userId = SecurityUtils.getUserId();
        meetingRtcService.stopRtcWorker(meetingId, userId);
        return AjaxResult.success();
    }

    /**
     * Worker 上传音频分片（离线模式）
     * 需 Worker 内部令牌验证。
     */
    @PostMapping("/chunk")
    public AjaxResult chunk(@PathVariable Long meetingId,
                            @RequestParam("file") MultipartFile file,
                            @RequestParam("participantIdentity") String participantIdentity,
                            @RequestParam(value = "speakerUserId", required = false) Long speakerUserId,
                            @RequestParam(value = "speakerDisplayName", required = false) String speakerDisplayName,
                            @RequestParam(value = "rtcTrackId", required = false) String rtcTrackId,
                            @RequestParam(value = "audioStartedAtMs", required = false) Long audioStartedAtMs,
                            @RequestParam(value = "audioEndedAtMs", required = false) Long audioEndedAtMs,
                            @RequestParam(value = "sequenceNo", required = false) Integer sequenceNo,
                            HttpServletRequest request) throws Exception
    {
        verifyWorkerAuthorization(request);
        meetingRtcService.processAudioChunk(meetingId, file, participantIdentity, speakerUserId, speakerDisplayName,
                rtcTrackId, audioStartedAtMs, audioEndedAtMs, sequenceNo);
        return AjaxResult.success();
    }

    /**
     * Worker 上报流式转写结果（Fun-ASR 实时模式）
     * status 为 "partial" 时仅推送前端；"final" 时持久化并触发总结。
     */
    @PostMapping("/transcript")
    public AjaxResult transcript(@PathVariable Long meetingId,
                                 @RequestParam("participantIdentity") String participantIdentity,
                                 @RequestParam("speakerDisplayName") String speakerDisplayName,
                                 @RequestParam(value = "speakerUserId", required = false) Long speakerUserId,
                                 @RequestParam("audioStartedAtMs") Long audioStartedAtMs,
                                 @RequestParam("audioEndedAtMs") Long audioEndedAtMs,
                                 @RequestParam("sequenceNo") Integer sequenceNo,
                                 @RequestParam("transcriptText") String transcriptText,
                                 @RequestParam("status") String status,
                                 HttpServletRequest request)
    {
        verifyWorkerAuthorization(request);
        meetingRtcService.receiveTranscript(meetingId, participantIdentity, speakerDisplayName,
                speakerUserId, audioStartedAtMs, audioEndedAtMs, sequenceNo, transcriptText, status);
        return AjaxResult.success();
    }

    /** Worker 启动回调 */
    @PostMapping("/worker-started")
    public AjaxResult workerStarted(@PathVariable Long meetingId, @RequestBody Map<String, Object> data,
                                    HttpServletRequest request)
    {
        verifyWorkerAuthorization(request);
        meetingRtcService.workerStarted(meetingId, data);
        return AjaxResult.success();
    }

    /** Worker 停止回调 */
    @PostMapping("/worker-stopped")
    public AjaxResult workerStopped(@PathVariable Long meetingId, @RequestBody Map<String, Object> data,
                                    HttpServletRequest request)
    {
        verifyWorkerAuthorization(request);
        meetingRtcService.workerStopped(meetingId, data);
        return AjaxResult.success();
    }

    /** Worker 心跳回调 */
    @PostMapping("/worker-heartbeat")
    public AjaxResult workerHeartbeat(@PathVariable Long meetingId, @RequestBody Map<String, Object> data,
                                      HttpServletRequest request)
    {
        verifyWorkerAuthorization(request);
        meetingRtcService.workerHeartbeat(meetingId, data);
        return AjaxResult.success();
    }

    /**
     * 校验 Worker 内部令牌
     * 从 Authorization 头中提取 Bearer token 与配置的 worker_internal_token 比对。
     */
    private void verifyWorkerAuthorization(HttpServletRequest request)
    {
        String authorization = request.getHeader("Authorization");
        String expectedToken = meetingProperties.getRtcWorkerInternalToken();
        if (StringUtils.isEmpty(expectedToken) || StringUtils.isEmpty(authorization) || !authorization.startsWith("Bearer ")
                || !expectedToken.equals(authorization.substring(7)))
        {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid worker token");
        }
    }
}
