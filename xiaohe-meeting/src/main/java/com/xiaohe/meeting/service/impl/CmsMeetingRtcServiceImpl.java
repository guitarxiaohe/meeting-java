package com.xiaohe.meeting.service.impl;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaohe.meeting.config.CmsMeetingProperties;
import com.xiaohe.meeting.domain.CmsMeetingParticipant;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.CmsMeetingSummary;
import com.xiaohe.meeting.domain.CmsMeetingTranscript;
import com.xiaohe.meeting.mapper.CmsMeetingMapper;
import com.xiaohe.meeting.service.ICmsMeetingRtcService;
import com.xiaohe.meeting.service.ICmsMeetingService;
import com.xiaohe.meeting.support.CmsMeetingRoomNameGenerator;
import com.xiaohe.common.core.domain.WsMessage;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.utils.StringUtils;
import com.xiaohe.framework.websocket.NotifyWebSocketHandler;
import com.xiaohe.system.service.ISysUserService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.*;

import static com.xiaohe.common.utils.SecurityUtils.getUsername;

/**
 * 会议 RTC 服务实现
 *
 * 职责：LiveKit Token 生成、RTC Worker 生命周期管理（启动/停止/心跳）、
 * 音频分片转写、Worker 流式转写接收（partial/final）、同说话人合并、
 * AI 实时/阶段总结的异步触发与推送。
 */
@Service
public class CmsMeetingRtcServiceImpl implements ICmsMeetingRtcService
{
    private static final Logger log = LoggerFactory.getLogger(CmsMeetingRtcServiceImpl.class);

    // ======================== 常量定义 ========================

    /** 小米接口最大重试次数 */
    private static final int XIAOMI_MAX_RETRIES = 3;
    /** 小米接口重试间隔（毫秒） */
    private static final long XIAOMI_RETRY_DELAY_MS = 1500L;
    /** 实时总结推送最小间隔（毫秒），防止频繁调用 AI */
    private static final long LIVE_SUMMARY_MIN_INTERVAL_MS = 5000L;
    /** RTC Worker 最近启动/心跳有效期（毫秒） */
    private static final long RTC_WORKER_FRESH_MS = 30000L;

    /** 会议状态：进行中 */
    private static final String STATUS_ACTIVE = "ACTIVE";
    /** 邀请状态：已接受 */
    private static final String INVITE_ACCEPTED = "ACCEPTED";
    /** 总结类型：阶段总结 */
    private static final String SUMMARY_STAGE = "STAGE";
    /** 总结类型：最终纪要 */
    private static final String SUMMARY_FINAL = "FINAL";
    /** RTC 状态：初始化 */
    private static final String RTC_STATUS_INIT = "INIT";
    /** RTC 状态：运行中 */
    private static final String RTC_STATUS_RUNNING = "RUNNING";
    /** RTC 状态：已停止 */
    private static final String RTC_STATUS_STOPPED = "STOPPED";
    /** RTC 状态：启动失败 */
    private static final String RTC_STATUS_FAILED = "FAILED";

    // ======================== 依赖注入 ========================

    @Autowired
    private CmsMeetingMapper meetingMapper;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private NotifyWebSocketHandler notifyWebSocketHandler;

    @Autowired
    private ICmsMeetingService meetingService;

    @Autowired
    private CmsMeetingProperties meetingProperties;

    @Autowired
    private CmsMeetingRoomNameGenerator roomNameGenerator;

    /** 异步任务线程池（用于总结生成等耗时操作异步化） */
    @Autowired(required = false)
    @Qualifier("threadPoolTaskExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestTemplate restTemplate = new RestTemplate();
    /** 实时总结限流表：meetingId -> 上次推送时间毫秒 */
    private final Map<Long, Long> liveSummaryThrottle = new ConcurrentHashMap<>();

    // ======================== RTC Token 与 Worker 生命周期 ========================

    /**
     * 生成 LiveKit RTC Token
     * 校验会议状态和参会人资格后，签发带有房间加入权限的 JWT Token。
     */
    @Override
    public Map<String, Object> generateRtcToken(Long meetingId, Long userId)
    {
        meetingService.clearPendingDisconnect(meetingId, userId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束");
        }
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, userId);
        if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            throw new RuntimeException("请先接受会议邀请");
        }
        SysUser user = getRequiredUser(userId);
        String participantIdentity = "user-" + userId;

        if (StringUtils.isEmpty(session.getRtcRoomName()))
        {
            session.setRtcRoomName(roomNameGenerator.generateAvailableRtcRoomName());
            meetingMapper.updateMeetingSession(session);
        }

        String token = generateLivekitToken(session.getRtcRoomName(), participantIdentity, user.getNickName());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("serverUrl", meetingProperties.getLivekitUrl());
        result.put("roomName", session.getRtcRoomName());
        result.put("participantToken", token);
        result.put("participantIdentity", participantIdentity);
        result.put("userId", userId);
        result.put("displayName", StringUtils.isNotEmpty(user.getNickName()) ? user.getNickName() : user.getUserName());
        result.put("host", Objects.equals(session.getHostUserId(), userId));

        return result;
    }

    /**
     * 启动 RTC Worker
     * 仅主持人可操作：生成 Worker 专用 Token → 调用 Worker 启动接口 → 更新 RTC 状态为 RUNNING。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startRtcWorker(Long meetingId, Long userId)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束");
        }
        if (!Objects.equals(session.getHostUserId(), userId))
        {
            throw new RuntimeException("只有主持人可以启动RTC");
        }
        startRtcWorkerInternal(session, getUsername());
    }

    /**
     * 确保 RTC Worker 已启动。
     * 由会议加入链路调用，不要求当前用户是主持人；只要会议有人真实加入，就启动 RTC。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureRtcWorkerStarted(Long meetingId, String operatorName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            return;
        }
        if (isRtcWorkerFresh(session))
        {
            return;
        }
        startRtcWorkerInternal(session, StringUtils.isNotEmpty(operatorName) ? operatorName : "system");
    }

    /**
     * 判断 RTC Worker 是否仍然活跃（RUNNING + 30s 内心跳或启动）。
     */
    private boolean isRtcWorkerFresh(CmsMeetingSession session)
    {
        if (!RTC_STATUS_RUNNING.equals(session.getRtcStatus()))
        {
            return false;
        }
        Date now = new Date();
        Date heartbeatAt = session.getRtcLastHeartbeatAt();
        if (heartbeatAt != null && now.getTime() - heartbeatAt.getTime() <= RTC_WORKER_FRESH_MS)
        {
            return true;
        }
        Date startedAt = session.getRtcStartedAt();
        return startedAt != null && now.getTime() - startedAt.getTime() <= RTC_WORKER_FRESH_MS;
    }

    /**
     * 内部启动 RTC Worker：生成 Worker Token → 调用 Worker HTTP 接口 → 更新 RTC 状态。
     */
    private void startRtcWorkerInternal(CmsMeetingSession session, String operatorName)
    {
        Long meetingId = session.getId();
        if (StringUtils.isEmpty(session.getRtcRoomName()))
        {
            session.setRtcRoomName(roomNameGenerator.generateAvailableRtcRoomName());
        }

        String workerIdentity = "worker-" + meetingId;
        String workerToken = generateLivekitToken(session.getRtcRoomName(), workerIdentity, "MeetingWorker");

        try
        {
            String workerUrl = meetingProperties.getRtcWorkerBaseUrl() + "/internal/meetings/start";
            Map<String, Object> requestBody = new LinkedHashMap<>();
            requestBody.put("meetingId", meetingId);
            requestBody.put("roomName", session.getRtcRoomName());
            requestBody.put("livekitUrl", meetingProperties.getLivekitUrl());
            requestBody.put("workerToken", workerToken);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Bearer " + meetingProperties.getRtcWorkerInternalToken());

            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(requestBody), headers);
            restTemplate.postForEntity(workerUrl, entity, String.class);

            session.setRtcStatus(RTC_STATUS_RUNNING);
            session.setRtcStartedAt(new Date());
            session.setRtcWorkerIdentity(workerIdentity);
            session.setAudioChunkSeconds(meetingProperties.getAudioChunkSeconds());
            session.setUpdateBy(operatorName);
            session.setUpdateTime(new Date());
            meetingMapper.updateMeetingSession(session);

            pushMeetingState(meetingId);
        }
        catch (HttpClientErrorException ex)
        {
            if (ex.getStatusCode().value() == 400 && StringUtils.contains(ex.getResponseBodyAsString(), "already running"))
            {
                session.setRtcStatus(RTC_STATUS_RUNNING);
                session.setRtcStartedAt(session.getRtcStartedAt() == null ? new Date() : session.getRtcStartedAt());
                session.setRtcWorkerIdentity(workerIdentity);
                session.setAudioChunkSeconds(meetingProperties.getAudioChunkSeconds());
                session.setUpdateBy(operatorName);
                session.setUpdateTime(new Date());
                meetingMapper.updateMeetingSession(session);
                pushMeetingState(meetingId);
                return;
            }
            handleRtcWorkerStartFailed(session, ex);
        }
        catch (Exception ex)
        {
            handleRtcWorkerStartFailed(session, ex);
        }
    }

    /**
     * Worker 启动失败处理：记录错误 → 更新 RTC 状态为 FAILED → 推送状态 → 抛异常。
     */
    private void handleRtcWorkerStartFailed(CmsMeetingSession session, Exception ex)
    {
        Long meetingId = session.getId();
        log.error("启动RTC Worker失败 meetingId={}", meetingId, ex);
        session.setRtcStatus(RTC_STATUS_FAILED);
        session.setLastError("启动RTC Worker失败: " + ex.getMessage());
        session.setUpdateBy("system");
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
        pushMeetingState(meetingId);
        throw new RuntimeException("启动RTC Worker失败: " + ex.getMessage());
    }

    /**
     * 停止 RTC Worker
     * 仅主持人可操作：调用 Worker 停止接口 → 更新 RTC 状态为 STOPPED。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stopRtcWorker(Long meetingId, Long userId)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!Objects.equals(session.getHostUserId(), userId))
        {
            throw new RuntimeException("只有主持人可以停止RTC");
        }

        try
        {
            String workerUrl = meetingProperties.getRtcWorkerBaseUrl() + "/internal/meetings/stop";
            Map<String, Object> requestBody = new LinkedHashMap<>();
            requestBody.put("meetingId", meetingId);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Bearer " + meetingProperties.getRtcWorkerInternalToken());

            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(requestBody), headers);
            restTemplate.postForEntity(workerUrl, entity, String.class);
        }
        catch (Exception ex)
        {
            log.warn("调用Worker停止接口失败 meetingId={}", meetingId, ex);
        }

        session.setRtcStatus(RTC_STATUS_STOPPED);
        session.setRtcStoppedAt(new Date());
        session.setUpdateBy(getUsername());
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);

        pushMeetingState(meetingId);
    }

    // ======================== Worker 回调 ========================

    /**
     * Worker 启动回调
     * ACTIVE 或 CLOSING 状态均接受，更新 RTC 状态为 RUNNING。
     */
    @Override
    public void workerStarted(Long meetingId, Map<String, Object> data)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()) && !"CLOSING".equals(session.getStatus()))
        {
            log.info("忽略过期的Worker启动回调 meetingId={}, status={}", meetingId, session.getStatus());
            return;
        }
        session.setRtcStatus(RTC_STATUS_RUNNING);
        session.setRtcStartedAt(new Date());
        session.setUpdateBy("system");
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
        pushMeetingState(meetingId);
    }

    /**
     * Worker 停止回调
     * 更新 RTC 状态为 STOPPED，若满足条件则自动触发最终纪要生成。
     */
    @Override
    public void workerStopped(Long meetingId, Map<String, Object> data)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        session.setRtcStatus(RTC_STATUS_STOPPED);
        session.setRtcStoppedAt(new Date());
        session.setUpdateBy("system");
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
        liveSummaryThrottle.remove(meetingId);
        if (shouldFinalizeAfterWorkerStopped(session, meetingId))
        {
            try
            {
                meetingService.finalizeMeetingBySystem(meetingId, "system");
                return;
            }
            catch (Exception ex)
            {
                log.error("Worker 停止后自动补最终纪要失败 meetingId={}", meetingId, ex);
            }
        }
        pushMeetingState(meetingId);
    }

    /**
     * Worker 心跳回调
     * 更新 last_heartbeat_at，用于超时检测。
     */
    @Override
    public void workerHeartbeat(Long meetingId, Map<String, Object> data)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        session.setRtcLastHeartbeatAt(new Date());
        session.setUpdateBy("system");
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
    }

    // ======================== 音频转写 ========================

    /**
     * 处理音频分片（离线模式）
     * Worker 上传音频片段，Java 端调用小米 ASR 转写后持久化并推送。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processAudioChunk(Long meetingId, MultipartFile file, String participantIdentity, Long speakerUserId,
                                  String speakerDisplayName, String rtcTrackId, Long audioStartedAtMs,
                                  Long audioEndedAtMs, Integer sequenceNo) throws IOException
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!canAcceptRtcPayload(session))
        {
            throw new RuntimeException("会议已结束");
        }
        if (file == null || file.isEmpty())
        {
            throw new RuntimeException("音频文件不能为空");
        }
        log.info("收到RTC音频片段 meetingId={}, participantIdentity={}, speakerUserId={}, sequenceNo={}, size={}",
                meetingId, participantIdentity, speakerUserId, sequenceNo, file.getSize());

        CmsMeetingParticipant speakerParticipant = null;
        if (speakerUserId != null)
        {
            speakerParticipant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(meetingId, speakerUserId);
        }

        CmsMeetingTranscript transcript = new CmsMeetingTranscript();
        transcript.setMeetingId(meetingId);
        transcript.setParticipantId(speakerParticipant != null ? speakerParticipant.getId() : null);
        transcript.setUserId(speakerUserId);
        transcript.setDisplayName(speakerDisplayName);
        transcript.setParticipantIdentity(participantIdentity);
        transcript.setRtcTrackId(rtcTrackId);
        transcript.setAudioStartedAt(toDate(audioStartedAtMs));
        transcript.setAudioEndedAt(toDate(audioEndedAtMs));
        transcript.setChunkStartedAt(toDate(audioStartedAtMs));
        transcript.setChunkEndedAt(toDate(audioEndedAtMs));
        transcript.setSourceType("RTC_PARTICIPANT");
        transcript.setSequenceNo(sequenceNo);
        transcript.setCreateBy("worker");
        transcript.setCreateTime(new Date());

        // 后端统一调用 ASR
        String transcriptText = transcribeAudio(file);
        if (StringUtils.isNotEmpty(transcriptText))
        {
            transcript.setTranscriptText(transcriptText);
            meetingMapper.insertMeetingTranscript(transcript);
            log.info("RTC转写成功 meetingId={}, participantIdentity={}, sequenceNo={}, textLength={}",
                    meetingId, participantIdentity, sequenceNo, transcriptText.length());
            pushMeetingTranscript(transcript);
            tryCreateStageSummary(session);
            return;
        }
        log.warn("RTC转写结果为空 meetingId={}, participantIdentity={}, sequenceNo={}",
                meetingId, participantIdentity, sequenceNo);
    }

    /**
     * 接收 Worker 流式转写结果（Fun-ASR 实时模式）
     *
     * partial：仅推送 WebSocket，不持久化。
     * final：同说话人合并去重后持久化，异步触发实时总结和阶段总结。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void receiveTranscript(Long meetingId, String participantIdentity, String speakerDisplayName,
                                  Long speakerUserId, Long audioStartedAtMs, Long audioEndedAtMs,
                                  Integer sequenceNo, String transcriptText, String status)
    {
        log.info("receiveTranscript 入参: meetingId={}, participant={}, userId={}, status={}, text={}, startMs={}, endMs={}, seq={}",
                meetingId, participantIdentity, speakerUserId, status, transcriptText, audioStartedAtMs, audioEndedAtMs, sequenceNo);

        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!canAcceptRtcPayload(session))
        {
            log.info("忽略过期的转写结果 meetingId={}, sessionStatus={}", meetingId, session.getStatus());
            return;
        }
        if (StringUtils.isEmpty(transcriptText))
        {
            log.info("转写文本为空，跳过 meetingId={}, participant={}", meetingId, participantIdentity);
            return;
        }

        CmsMeetingParticipant speakerParticipant = null;
        if (speakerUserId != null)
        {
            speakerParticipant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(meetingId, speakerUserId);
            log.info("查找参会人: meetingId={}, userId={}, found={}", meetingId, speakerUserId, speakerParticipant != null);
        }

        if ("partial".equals(status))
        {
            // partial: 仅推送到前端展示，不落库
            Map<String, Object> partialData = new LinkedHashMap<>();
            partialData.put("participantIdentity", participantIdentity);
            partialData.put("userId", speakerUserId);
            partialData.put("displayName", speakerDisplayName);
            partialData.put("transcriptText", transcriptText);
            partialData.put("audioStartedAt", toDate(audioStartedAtMs));
            partialData.put("audioEndedAt", toDate(audioEndedAtMs));
            pushMeetingTranscriptPartial(meetingId, partialData);
            // 将 partial 结果也纳入实时总结上下文
            dispatchAsyncLiveSummary(meetingId, buildTransientTranscript(meetingId, participantIdentity, speakerDisplayName,
                    speakerUserId, audioStartedAtMs, audioEndedAtMs, transcriptText));
            log.info("partial 推送完成 meetingId={}, participant={}", meetingId, participantIdentity);
            return;
        }

        // final: 同说话人合并 → 持久化 → 推送
        Date now = new Date();
        boolean merged = false;
        Long speakerParticipantId = speakerParticipant != null ? speakerParticipant.getId() : null;

        if (speakerParticipantId != null)
        {
            // 查找同一参会人最近一条 final 转写
            CmsMeetingTranscript latest = meetingMapper.selectLatestTranscriptForMerge(
                    meetingId, speakerParticipantId, "RTC_PARTICIPANT");
            if (latest != null && latest.getAudioEndedAt() != null)
            {
                long gapMs = (toDate(audioStartedAtMs) != null ? toDate(audioStartedAtMs).getTime() : now.getTime())
                        - latest.getAudioEndedAt().getTime();
                boolean sameText = StringUtils.isNotEmpty(latest.getTranscriptText())
                        && latest.getTranscriptText().equals(transcriptText);
                if (sameText)
                {
                    log.info("同说话人+同文本，跳过重复插入 meetingId={}, participantId={}, text={}",
                            meetingId, speakerParticipantId, transcriptText);
                    return;
                }
                // 时间窗口 10s 内视为连续发言，合并到同一条
                if (gapMs >= -1000 && gapMs <= 10000)
                {
                    Date audioEndedAt = toDate(audioEndedAtMs);
                    String appendText = resolveMergeSuffix(latest.getTranscriptText(), transcriptText);
                    if (StringUtils.isEmpty(appendText))
                    {
                        log.info("同说话人合并命中重叠文本，无新增内容 meetingId={}, participantId={}",
                                meetingId, speakerParticipantId);
                        return;
                    }
                    if (audioEndedAt == null) audioEndedAt = now;
                    meetingMapper.mergeTranscriptText(latest.getId(), appendText, audioEndedAt);
                    latest.setTranscriptText((latest.getTranscriptText() == null ? "" : latest.getTranscriptText()) + appendText);
                    latest.setAudioEndedAt(audioEndedAt);
                    pushMeetingTranscript(latest);
                    log.info("同说话人合并 transcript: id={}, meetingId={}, participantId={}, gapMs={}",
                            latest.getId(), meetingId, speakerParticipantId, gapMs);
                    merged = true;
                }
            }
        }

        if (!merged)
        {
            CmsMeetingTranscript transcript = new CmsMeetingTranscript();
            transcript.setMeetingId(meetingId);
            transcript.setParticipantId(speakerParticipantId);
            transcript.setUserId(speakerUserId);
            transcript.setDisplayName(speakerDisplayName);
            transcript.setParticipantIdentity(participantIdentity);
            transcript.setAudioStartedAt(toDate(audioStartedAtMs));
            transcript.setAudioEndedAt(toDate(audioEndedAtMs));
            transcript.setChunkStartedAt(toDate(audioStartedAtMs));
            transcript.setChunkEndedAt(toDate(audioEndedAtMs));
            transcript.setSourceType("RTC_PARTICIPANT");
            transcript.setSequenceNo(sequenceNo);
            transcript.setTranscriptText(transcriptText);
            transcript.setAsrProvider("fun-asr");
            transcript.setMergedSegmentCount(1);
            transcript.setCreateBy("worker");
            transcript.setCreateTime(now);

            log.info("准备 insertMeetingTranscript: meetingId={}, text={}, sourceType={}",
                    meetingId, transcriptText, transcript.getSourceType());
            meetingMapper.insertMeetingTranscript(transcript);
            log.info("insertMeetingTranscript 成功: id={}, meetingId={}, participant={}, seq={}",
                    transcript.getId(), meetingId, participantIdentity, sequenceNo);

            try
            {
                pushMeetingTranscript(transcript);
            }
            catch (Exception ex)
            {
                log.error("推送 meeting_transcript WebSocket 失败（不影响落库）: meetingId={}", meetingId, ex);
            }
        }

        dispatchAsyncLiveSummary(meetingId, null);
        dispatchAsyncStageSummary(meetingId);
    }

    // ======================== 异步任务分发（事务提交后执行） ========================

    /**
     * 实时总结异步分发
     * 在事务提交后执行，避免尚未落库的转写数据参与总结。可附带 transientTranscript 让 partial 也参与上下文。
     */
    private void dispatchAsyncLiveSummary(final Long meetingId, final CmsMeetingTranscript transientTranscript)
    {
        dispatchAfterCommit(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    CmsMeetingSession currentSession = getRequiredSession(meetingId);
                    tryPushLiveSummary(currentSession, transientTranscript);
                }
                catch (Exception ex)
                {
                    log.error("实时总结推送失败（异步，不影响转写）: meetingId={}", meetingId, ex);
                }
            }
        });
    }

    /**
     * 阶段总结异步分发
     * 事务提交后执行，保证频控逻辑在数据稳定的基础上触发。
     */
    private void dispatchAsyncStageSummary(final Long meetingId)
    {
        dispatchAfterCommit(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    CmsMeetingSession currentSession = getRequiredSession(meetingId);
                    tryCreateStageSummary(currentSession);
                }
                catch (Exception ex)
                {
                    log.error("阶段总结触发失败（异步，不影响转写）: meetingId={}", meetingId, ex);
                }
            }
        });
    }

    /**
     * 在事务提交后注册回调后通过线程池异步执行
     * 如当前不在事务中则直接异步执行。
     */
    private void dispatchAfterCommit(final Runnable task)
    {
        if (TransactionSynchronizationManager.isSynchronizationActive())
        {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
            {
                @Override
                public void afterCommit()
                {
                    executeAsync(task);
                }
            });
            return;
        }
        executeAsync(task);
    }

    /** 通过线程池或守护线程执行异步任务 */
    private void executeAsync(Runnable task)
    {
        if (task == null)
        {
            return;
        }
        if (threadPoolTaskExecutor != null)
        {
            threadPoolTaskExecutor.execute(task);
            return;
        }
        Thread thread = new Thread(task, "meeting-rtc-summary");
        thread.setDaemon(true);
        thread.start();
    }

    // ======================== LiveKit Token 生成 ========================

    /**
     * 生成 LiveKit JWT Token
     * 使用 HMAC SHA256 签名，24 小时过期，授权 roomJoin + canPublish + canSubscribe + canPublishData。
     */
    private String generateLivekitToken(String roomName, String identity, String name)
    {
        try
        {
            String apiKey = meetingProperties.getLivekitApiKey();
            String apiSecret = meetingProperties.getLivekitApiSecret();

            byte[] keyBytes = apiSecret.getBytes(StandardCharsets.UTF_8);
            SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "HmacSHA256");

            Map<String, Object> videoGrants = new LinkedHashMap<>();
            videoGrants.put("roomJoin", true);
            videoGrants.put("room", roomName);
            videoGrants.put("canPublish", true);
            videoGrants.put("canSubscribe", true);
            videoGrants.put("canPublishData", true);

            long now = System.currentTimeMillis() / 1000;
            String token = Jwts.builder()
                    .setIssuer(apiKey)
                    .setSubject(identity)
                    .setAudience("livekit")
                    .claim("name", name)
                    .claim("video", videoGrants)
                    .setIssuedAt(new Date(now * 1000))
                    .setExpiration(new Date((now + 86400) * 1000))
                    .signWith(SignatureAlgorithm.HS256, keySpec)
                    .compact();

            return token;
        }
        catch (Exception ex)
        {
            log.error("生成LiveKit Token失败", ex);
            throw new RuntimeException("生成LiveKit Token失败: " + ex.getMessage());
        }
    }

    // ======================== WebSocket 推送 ========================

    /** 广播会议状态更新（meeting_state） */
    private void pushMeetingState(Long meetingId)
    {
        CmsMeetingSession session = meetingMapper.selectMeetingSessionById(meetingId);
        List<CmsMeetingParticipant> participants = meetingMapper.selectMeetingParticipantListByMeetingId(meetingId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("session", session);
        data.put("participants", participants);

        sendMeetingEvent(meetingId, "meeting_state", "会议状态更新", data);
    }

    /** 推送已确认转写（meeting_transcript） */
    private void pushMeetingTranscript(CmsMeetingTranscript transcript)
    {
        sendMeetingEvent(transcript.getMeetingId(), "meeting_transcript", "会议转写更新", transcript);
    }

    /** 推送流式转写中间结果（meeting_transcript_partial） */
    private void pushMeetingTranscriptPartial(Long meetingId, Object data)
    {
        sendMeetingEvent(meetingId, "meeting_transcript_partial", "转写进行中", data);
    }

    /** 推送阶段总结 */
    private void pushMeetingStageSummary(CmsMeetingSummary summary)
    {
        sendMeetingEvent(summary.getMeetingId(), "meeting_stage_summary", "会议阶段总结", summary);
    }

    /** 推送实时总结 */
    private void pushMeetingLiveSummary(Long meetingId, String summaryText, int sourceTranscriptCount, Date updatedAt)
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("meetingId", meetingId);
        data.put("summaryText", summaryText);
        data.put("sourceTranscriptCount", sourceTranscriptCount);
        data.put("updatedAt", updatedAt);
        sendMeetingEvent(meetingId, "meeting_live_summary", "AI实时总结", data);
    }

    /**
     * 向会议全体已接受参会人发送 WebSocket 事件
     * @param meetingId 会议ID
     * @param type 事件类型
     * @param title 事件标题
     * @param data 事件数据体
     */
    private void sendMeetingEvent(Long meetingId, String type, String title, Object data)
    {
        List<Long> userIds = meetingMapper.selectAcceptedUserIdsByMeetingId(meetingId);
        if (userIds == null || userIds.isEmpty())
        {
            return;
        }
        WsMessage message = new WsMessage();
        message.setType(type);
        message.setTitle(title);
        message.setData(data);
        String json = JSON.toJSONString(message);
        for (Long userId : userIds)
        {
            notifyWebSocketHandler.sendToUser(userId, json);
        }
    }

    // ======================== AI 总结生成 ========================

    /**
     * 尝试生成阶段总结
     * 频控：距上次总结需达到配置的时间间隔。仅对新增部分做增量总结。
     */
    private void tryCreateStageSummary(CmsMeetingSession session)
    {
        try
        {
            Date lastStageSummaryAt = session.getLastStageSummaryAt();
            long intervalMinutes = Math.max(1, meetingProperties.getStageSummaryIntervalMinutes() == null
                    ? 3 : meetingProperties.getStageSummaryIntervalMinutes());
            long nowTime = System.currentTimeMillis();
            if (lastStageSummaryAt != null && nowTime - lastStageSummaryAt.getTime() < intervalMinutes * 60 * 1000)
            {
                return;
            }
            List<CmsMeetingTranscript> transcripts = meetingMapper.selectMeetingTranscriptListByMeetingId(session.getId());
            if (transcripts == null || transcripts.isEmpty())
            {
                return;
            }
            CmsMeetingSummary lastStageSummary = meetingMapper.selectLastStageMeetingSummaryByMeetingId(session.getId());
            int startIndex = lastStageSummary == null || lastStageSummary.getSourceTranscriptCount() == null
                    ? 0 : lastStageSummary.getSourceTranscriptCount();
            if (transcripts.size() <= startIndex)
            {
                return;
            }
            List<CmsMeetingTranscript> incrementTranscripts = transcripts.subList(startIndex, transcripts.size());
            String summaryText = summarizeMeeting(session, incrementTranscripts, false);
            CmsMeetingSummary summary = new CmsMeetingSummary();
            summary.setMeetingId(session.getId());
            summary.setSummaryType(SUMMARY_STAGE);
            summary.setSummaryIndex(lastStageSummary == null || lastStageSummary.getSummaryIndex() == null
                    ? 1 : lastStageSummary.getSummaryIndex() + 1);
            summary.setSummaryText(summaryText);
            summary.setSourceTranscriptCount(transcripts.size());
            summary.setCreateBy("worker");
            summary.setCreateTime(new Date());
            meetingMapper.insertMeetingSummary(summary);

            session.setLastStageSummaryAt(new Date());
            session.setUpdateBy("worker");
            session.setUpdateTime(new Date());
            meetingMapper.updateMeetingSession(session);
            pushMeetingStageSummary(summary);
        }
        catch (Exception ex)
        {
            log.warn("阶段总结生成失败 meetingId={}", session.getId(), ex);
        }
    }

    /**
     * 判断是否接受 RTC 数据
     * ACTIVE 或 CLOSING 状态均允许接收（关闭过程中需排空尾部转写）。
     */
    private boolean canAcceptRtcPayload(CmsMeetingSession session)
    {
        if (session == null)
        {
            return false;
        }
        if (STATUS_ACTIVE.equals(session.getStatus()))
        {
            return true;
        }
        if ("CLOSING".equals(session.getStatus()))
        {
            return true;
        }
        return RTC_STATUS_RUNNING.equals(session.getRtcStatus());
    }

    /**
     * 计算合并后文本
     * 去除 incoming 与 existing 的重叠部分，返回纯增量。无增量返回空字符串。
     */
    private String resolveMergeSuffix(String existingText, String incomingText)
    {
        String normalizedIncoming = StringUtils.trim(incomingText);
        if (StringUtils.isEmpty(normalizedIncoming))
        {
            return "";
        }
        String normalizedExisting = existingText == null ? "" : existingText;
        // 完全相同或 existing 以 incoming 结尾 → 无新增
        if (normalizedIncoming.equals(normalizedExisting) || normalizedExisting.endsWith(normalizedIncoming))
        {
            return "";
        }
        // incoming 以 existing 开头 → 返回后半段
        if (normalizedIncoming.startsWith(normalizedExisting))
        {
            return normalizedIncoming.substring(normalizedExisting.length());
        }
        // 查找最大重叠段
        int maxOverlap = Math.min(normalizedExisting.length(), normalizedIncoming.length());
        for (int overlap = maxOverlap; overlap > 0; overlap--)
        {
            if (normalizedExisting.endsWith(normalizedIncoming.substring(0, overlap)))
            {
                return normalizedIncoming.substring(overlap);
            }
        }
        return normalizedIncoming;
    }

    /**
     * 判断 Worker 停止后是否需要自动生成最终纪要
     * ACTIVE/CLOSING 状态均触发，或没有已存在的最终纪要时兜底。
     */
    private boolean shouldFinalizeAfterWorkerStopped(CmsMeetingSession session, Long meetingId)
    {
        if (session == null)
        {
            return false;
        }
        if (STATUS_ACTIVE.equals(session.getStatus()) || "CLOSING".equals(session.getStatus()))
        {
            return true;
        }
        return meetingMapper.selectFinalMeetingSummaryByMeetingId(meetingId) == null;
    }

    // ======================== 实时总结 ========================

    /** 对已持久化转写生成实时总结 */
    private void tryPushLiveSummary(CmsMeetingSession session) throws IOException
    {
        tryPushLiveSummary(session, null);
    }

    /**
     * 生成实时总结并推送
     * 限流 5s 间隔。优先调用 AI 模型，失败则降级为转写拼接文本。
     * @param transientTranscript 可选的 transient 转写（partial），供实时总结参考
     */
    private void tryPushLiveSummary(CmsMeetingSession session, CmsMeetingTranscript transientTranscript) throws IOException
    {
        long nowTime = System.currentTimeMillis();
        Long lastPushedAt = liveSummaryThrottle.get(session.getId());
        if (lastPushedAt != null && nowTime - lastPushedAt < LIVE_SUMMARY_MIN_INTERVAL_MS)
        {
            return;
        }
        List<CmsMeetingTranscript> transcripts = mergeLiveSummaryTranscripts(
                meetingMapper.selectMeetingTranscriptListByMeetingId(session.getId()), transientTranscript);
        if (transcripts == null || transcripts.isEmpty())
        {
            return;
        }
        String summaryText;
        try
        {
            summaryText = summarizeLiveMeeting(session, transcripts);
        }
        catch (Exception ex)
        {
            log.warn("实时总结模型调用失败，降级为转写整理文本 meetingId={}", session.getId(), ex);
            summaryText = buildFallbackLiveSummary(transcripts);
        }
        String normalizedSummary = StringUtils.trim(summaryText);
        if (StringUtils.isEmpty(normalizedSummary))
        {
            return;
        }
        Date updatedAt = new Date();
        liveSummaryThrottle.put(session.getId(), nowTime);
        pushMeetingLiveSummary(session.getId(), normalizedSummary, transcripts.size(), updatedAt);
    }

    /** AI 降级：取最近 6 条转写拼接为纯文本总结 */
    private String buildFallbackLiveSummary(List<CmsMeetingTranscript> transcripts)
    {
        if (transcripts == null || transcripts.isEmpty())
        {
            return "";
        }
        int start = Math.max(0, transcripts.size() - 6);
        StringBuilder builder = new StringBuilder();
        for (int i = start; i < transcripts.size(); i++)
        {
            CmsMeetingTranscript transcript = transcripts.get(i);
            String text = StringUtils.trim(transcript.getTranscriptText());
            if (StringUtils.isEmpty(text))
            {
                continue;
            }
            if (builder.length() > 0)
            {
                builder.append(" ");
            }
            String name = StringUtils.trim(transcript.getDisplayName());
            if (StringUtils.isNotEmpty(name))
            {
                builder.append(name).append("提到：");
            }
            builder.append(text);
        }
        return builder.toString();
    }

    /** 构建临时转写对象（用于 partial 参与实时总结上下文） */
    private CmsMeetingTranscript buildTransientTranscript(Long meetingId, String participantIdentity, String speakerDisplayName,
                                                          Long speakerUserId, Long audioStartedAtMs, Long audioEndedAtMs,
                                                          String transcriptText)
    {
        CmsMeetingTranscript transcript = new CmsMeetingTranscript();
        transcript.setMeetingId(meetingId);
        transcript.setUserId(speakerUserId);
        transcript.setDisplayName(speakerDisplayName);
        transcript.setParticipantIdentity(participantIdentity);
        transcript.setAudioStartedAt(toDate(audioStartedAtMs));
        transcript.setAudioEndedAt(toDate(audioEndedAtMs));
        transcript.setChunkStartedAt(toDate(audioStartedAtMs));
        transcript.setChunkEndedAt(toDate(audioEndedAtMs));
        transcript.setSourceType("RTC_PARTICIPANT");
        transcript.setTranscriptText(transcriptText);
        return transcript;
    }

    /**
     * 将 transient 转写合并到已持久化列表末尾
     * 同参会人 adjacent 合并，不同参会人追加，用于实时总结上下文。
     */
    private List<CmsMeetingTranscript> mergeLiveSummaryTranscripts(List<CmsMeetingTranscript> persistedTranscripts,
                                                                   CmsMeetingTranscript transientTranscript)
    {
        List<CmsMeetingTranscript> merged = new ArrayList<>();
        if (persistedTranscripts != null && !persistedTranscripts.isEmpty())
        {
            merged.addAll(persistedTranscripts);
        }
        if (transientTranscript == null || StringUtils.isEmpty(StringUtils.trim(transientTranscript.getTranscriptText())))
        {
            return merged;
        }
        if (merged.isEmpty())
        {
            merged.add(transientTranscript);
            return merged;
        }

        CmsMeetingTranscript latest = merged.get(merged.size() - 1);
        boolean sameParticipant = StringUtils.isNotEmpty(transientTranscript.getParticipantIdentity())
                && transientTranscript.getParticipantIdentity().equals(latest.getParticipantIdentity());
        if (!sameParticipant)
        {
            merged.add(transientTranscript);
            return merged;
        }

        String appendText = resolveMergeSuffix(latest.getTranscriptText(), transientTranscript.getTranscriptText());
        if (StringUtils.isEmpty(appendText))
        {
            return merged;
        }

        CmsMeetingTranscript preview = new CmsMeetingTranscript();
        preview.setId(latest.getId());
        preview.setMeetingId(latest.getMeetingId());
        preview.setParticipantId(latest.getParticipantId());
        preview.setUserId(latest.getUserId());
        preview.setDisplayName(latest.getDisplayName());
        preview.setParticipantIdentity(latest.getParticipantIdentity());
        preview.setAudioStartedAt(latest.getAudioStartedAt());
        preview.setAudioEndedAt(transientTranscript.getAudioEndedAt() == null ? latest.getAudioEndedAt() : transientTranscript.getAudioEndedAt());
        preview.setChunkStartedAt(latest.getChunkStartedAt());
        preview.setChunkEndedAt(transientTranscript.getChunkEndedAt() == null ? latest.getChunkEndedAt() : transientTranscript.getChunkEndedAt());
        preview.setSourceType(latest.getSourceType());
        preview.setTranscriptText((latest.getTranscriptText() == null ? "" : latest.getTranscriptText()) + appendText);
        merged.set(merged.size() - 1, preview);
        return merged;
    }

    // ======================== 小米 AI 调用 ========================

    /** 调用小米 ASR 进行音频转写 */
    private String transcribeAudio(MultipartFile file) throws IOException
    {
        if (StringUtils.isEmpty(meetingProperties.getXiaomiApiKey()))
        {
            throw new RuntimeException("未配置小米 ASR API Key");
        }
        String contentType = StringUtils.isEmpty(file.getContentType()) ? "audio/wav" : file.getContentType();
        String base64Audio = Base64.getEncoder().encodeToString(file.getBytes());
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("model", meetingProperties.getXiaomiAsrModel());

        List<Object> contents = new ArrayList<>();
        Map<String, Object> audioBlock = new LinkedHashMap<>();
        audioBlock.put("type", "input_audio");
        Map<String, Object> inputAudio = new LinkedHashMap<>();
        inputAudio.put("data", "data:" + contentType + ";base64," + base64Audio);
        audioBlock.put("input_audio", inputAudio);
        contents.add(audioBlock);

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", contents);
        root.put("messages", Collections.singletonList(message));
        Map<String, Object> asrOptions = new LinkedHashMap<>();
        asrOptions.put("language", "zh");
        root.put("asr_options", asrOptions);
        return executeXiaomiChat(root);
    }

    /** 调用小米 AI 生成会议总结 */
    private String summarizeMeeting(CmsMeetingSession session, List<CmsMeetingTranscript> transcripts, boolean isFinal) throws IOException
    {
        if (StringUtils.isEmpty(meetingProperties.getXiaomiApiKey()))
        {
            throw new RuntimeException("未配置小米总结 API Key");
        }
        StringBuilder transcriptBuilder = new StringBuilder();
        for (CmsMeetingTranscript transcript : transcripts)
        {
            transcriptBuilder.append('[')
                    .append(transcript.getDisplayName())
                    .append("] ")
                    .append(transcript.getTranscriptText())
                    .append('\n');
        }

        String prompt = isFinal
                ? "你是会议纪要助手。请基于以下会议转写，输出结构化中文纪要，包含：会议主题、关键结论、待办事项（责任人+事项）、风险与补充。"
                : "你是会议阶段总结助手。请基于以下新增会议转写，输出简洁中文阶段总结，包含：本阶段讨论重点、已达成结论、待确认事项。";

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("model", meetingProperties.getXiaomiSummaryModel());
        List<Map<String, Object>> messages = new ArrayList<>();

        Map<String, Object> systemMessage = new LinkedHashMap<>();
        systemMessage.put("role", "system");
        systemMessage.put("content", prompt);
        messages.add(systemMessage);

        Map<String, Object> userMessage = new LinkedHashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", "会议标题：" + session.getTitle() + "\n主持人：" + resolveHostDisplayName(session) + "\n转写内容：\n" + transcriptBuilder);
        messages.add(userMessage);
        root.put("messages", messages);
        return executeXiaomiChat(root);
    }

    /** 调用小米 AI 生成实时滚动总结 */
    private String summarizeLiveMeeting(CmsMeetingSession session, List<CmsMeetingTranscript> transcripts) throws IOException
    {
        if (StringUtils.isEmpty(meetingProperties.getXiaomiApiKey()))
        {
            throw new RuntimeException("未配置小米总结 API Key");
        }
        StringBuilder transcriptBuilder = new StringBuilder();
        for (CmsMeetingTranscript transcript : transcripts)
        {
            transcriptBuilder.append('[')
                    .append(transcript.getDisplayName())
                    .append("] ")
                    .append(transcript.getTranscriptText())
                    .append('\n');
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("model", meetingProperties.getXiaomiSummaryModel());
        List<Map<String, Object>> messages = new ArrayList<>();

        Map<String, Object> systemMessage = new LinkedHashMap<>();
        systemMessage.put("role", "system");
        systemMessage.put("content",
                "你是会议实时纪要助手。请根据当前全部会议转写，持续整理成一份自然、简洁、可直接阅读的中文会议纪要。"
                        + "允许对原话做改写，但要保持原意。输出不要分段编号，不要写'阶段总结'或'最终总结'字样，"
                        + "直接给出一份会随着讨论推进而不断完善的纪要正文。");
        messages.add(systemMessage);

        Map<String, Object> userMessage = new LinkedHashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", "会议标题：" + session.getTitle() + "\n主持人：" + resolveHostDisplayName(session) + "\n转写内容：\n" + transcriptBuilder);
        messages.add(userMessage);
        root.put("messages", messages);
        return executeXiaomiChat(root);
    }

    /** 执行小米 Chat API 调用并提取返回文本 */
    private String executeXiaomiChat(Map<String, Object> requestBody) throws IOException
    {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(meetingProperties.getXiaomiApiKey());
        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(requestBody), headers);
        ResponseEntity<String> response = executeXiaomiChatWithRetry(entity);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null)
        {
            throw new RuntimeException("小米接口调用失败");
        }
        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.size() == 0)
        {
            throw new RuntimeException("小米接口未返回有效结果");
        }
        JsonNode contentNode = choices.get(0).path("message").path("content");
        if (contentNode.isTextual())
        {
            return contentNode.asText();
        }
        if (contentNode.isArray())
        {
            StringBuilder builder = new StringBuilder();
            for (JsonNode node : contentNode)
            {
                if (node.has("text"))
                {
                    builder.append(node.path("text").asText());
                }
            }
            return builder.toString();
        }
        return contentNode.toString();
    }

    /** 带限流重试的小米 Chat 调用 */
    private ResponseEntity<String> executeXiaomiChatWithRetry(HttpEntity<String> entity)
    {
        HttpClientErrorException.TooManyRequests lastRateLimitException = null;
        for (int attempt = 1; attempt <= XIAOMI_MAX_RETRIES; attempt++)
        {
            try
            {
                return restTemplate.exchange(resolveXiaomiChatUrl(), HttpMethod.POST, entity, String.class);
            }
            catch (HttpClientErrorException.TooManyRequests ex)
            {
                lastRateLimitException = ex;
                if (attempt >= XIAOMI_MAX_RETRIES)
                {
                    break;
                }
                long delayMs = XIAOMI_RETRY_DELAY_MS * attempt;
                log.warn("小米接口触发限流，第{}次重试，{}ms后继续", attempt, delayMs);
                sleepQuietly(delayMs);
            }
        }
        String responseBody = lastRateLimitException == null ? "" : lastRateLimitException.getResponseBodyAsString();
        throw new RuntimeException("小米接口限流，请稍后重试。" + (StringUtils.isEmpty(responseBody) ? "" : " " + responseBody), lastRateLimitException);
    }

    /** 根据 API Key 前缀自动选择小米 Token Plan 或标准 API 地址 */
    private String resolveXiaomiChatUrl()
    {
        String apiKey = meetingProperties.getXiaomiApiKey();
        String chatUrl = meetingProperties.getXiaomiChatUrl();
        if (StringUtils.isEmpty(chatUrl))
        {
            return "https://token-plan-cn.xiaomimimo.com/v1/chat/completions";
        }
        if (StringUtils.isNotEmpty(apiKey) && apiKey.startsWith("tp-"))
        {
            if (chatUrl.contains("/anthropic") || chatUrl.endsWith("xiaomimimo.com"))
            {
                return "https://token-plan-cn.xiaomimimo.com/v1/chat/completions";
            }
            if (chatUrl.contains("api.xiaomimimo.com"))
            {
                return chatUrl.replace("https://api.xiaomimimo.com", "https://token-plan-cn.xiaomimimo.com");
            }
        }
        return chatUrl;
    }

    /** 安静休眠指定毫秒，被中断时抛 RuntimeException */
    private void sleepQuietly(long delayMs)
    {
        try
        {
            Thread.sleep(delayMs);
        }
        catch (InterruptedException ex)
        {
            Thread.currentThread().interrupt();
            throw new RuntimeException("等待小米接口重试时被中断", ex);
        }
    }

    // ======================== 数据查询辅助 ========================

    /** 查询会议记录，不存在则抛异常 */
    private CmsMeetingSession getRequiredSession(Long meetingId)
    {
        CmsMeetingSession session = meetingMapper.selectMeetingSessionById(meetingId);
        if (session == null)
        {
            throw new RuntimeException("会议不存在");
        }
        return session;
    }

    /** 查询参会人记录，不存在则抛异常 */
    private CmsMeetingParticipant getRequiredParticipant(Long meetingId, Long userId)
    {
        CmsMeetingParticipant participant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(meetingId, userId);
        if (participant == null)
        {
            throw new RuntimeException("当前用户不在该会议中");
        }
        return participant;
    }

    /** 查询用户记录，不存在则抛异常 */
    private SysUser getRequiredUser(Long userId)
    {
        SysUser user = userService.selectUserById(userId);
        if (user == null)
        {
            throw new RuntimeException("当前登录用户不存在");
        }
        return user;
    }

    /** 毫秒时间戳转 Date，null 安全。 */
    private Date toDate(Long milliseconds)
    {
        return milliseconds == null ? null : new Date(milliseconds);
    }

    /** 解析主持人显示名：优先昵称，兜底用户名。 */
    private String resolveHostDisplayName(CmsMeetingSession session)
    {
        if (session == null)
        {
            return "";
        }
        if (StringUtils.isNotEmpty(session.getHostNickName()))
        {
            return session.getHostNickName();
        }
        return session.getHostUserName();
    }
}
