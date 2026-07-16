package com.xiaohe.meeting.service.impl;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaohe.meeting.config.CmsMeetingProperties;
import com.xiaohe.meeting.domain.CmsMeetingParticipant;
import com.xiaohe.meeting.domain.CmsMeetingSession;
import com.xiaohe.meeting.domain.CmsMeetingSummary;
import com.xiaohe.meeting.domain.CmsMeetingTranscript;
import com.xiaohe.meeting.domain.bo.CmsMeetingCreateRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInteractionRequest;
import com.xiaohe.meeting.domain.bo.CmsMeetingInviteRequest;
import com.xiaohe.meeting.domain.vo.CmsMeetingDetailVo;
import com.xiaohe.meeting.domain.vo.CmsMeetingInteractionVo;
import com.xiaohe.meeting.domain.vo.CmsMeetingPendingVo;
import com.xiaohe.meeting.mapper.CmsMeetingMapper;
import com.xiaohe.meeting.service.ICmsMeetingRtcService;
import com.xiaohe.meeting.service.ICmsMeetingService;
import com.xiaohe.meeting.support.CmsMeetingLinkSupport;
import com.xiaohe.meeting.support.CmsMeetingRoomNameGenerator;
import com.xiaohe.meeting.utils.MeetingUtils;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.common.core.domain.WsMessage;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.utils.StringUtils;
import com.xiaohe.framework.websocket.NotifyPushService;
import com.xiaohe.framework.websocket.NotifyWebSocketHandler;
import com.xiaohe.system.mapper.SysUserMapper;
import com.xiaohe.system.service.ISysUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.*;
import java.util.stream.Collectors;

import static com.xiaohe.common.config.XiaoHeConfig.getBaseUrlPath;
import static com.xiaohe.common.utils.SecurityUtils.getUserId;


/**
 * 会议业务服务实现
 *
 * 职责：会议生命周期管理（创建/加入/离开/结束）、参会人管理、互动消息、
 * 音频转写、AI 总结生成、WebSocket 实时推送、钉钉纪要通知、屏幕共享控制。
 */
@Service
public class CmsMeetingServiceImpl implements ICmsMeetingService
{
    private static final Logger log = LoggerFactory.getLogger(CmsMeetingServiceImpl.class);

    // ======================== 常量定义 ========================

    /** 小米接口最大重试次数 */
    private static final int XIAOMI_MAX_RETRIES = 3;
    /** 小米接口重试间隔（毫秒） */
    private static final long XIAOMI_RETRY_DELAY_MS = 1500L;
    /** 异步关闭回退延迟（秒），Worker 回调超时后兜底执行 */
    private static final long STOP_MEETING_FALLBACK_DELAY_SECONDS = 30L;
    /** 临时断线宽限期（分钟） */
    private static final long DISCONNECT_GRACE_PERIOD_MINUTES = 5L;

    /** 会议状态：进行中 */
    private static final String STATUS_ACTIVE = "ACTIVE";
    /** 会议状态：关闭中（已触发关闭，等待 Worker 回调） */
    private static final String STATUS_CLOSING = "CLOSING";
    /** 会议状态：关闭成功 */
    private static final String STATUS_CLOSED_SUCCESS = "CLOSED_SUCCESS";
    /** 会议状态：关闭失败 */
    private static final String STATUS_CLOSE_FAILED = "CLOSE_FAILED";
    /** 会议状态：未开始 */
    private static final String STATUS_NOT_STARTED = "NOT_STARTED";
    /** 邀请状态：待处理 */
    private static final String INVITE_PENDING = "PENDING";
    /** 邀请状态：已接受 */
    private static final String INVITE_ACCEPTED = "ACCEPTED";
    /** 邀请状态：已拒绝 */
    private static final String INVITE_DECLINED = "DECLINED";
    /** 邀请状态：已离开 */
    private static final String INVITE_LEFT = "LEFT";
    /** 总结类型：阶段总结 */
    private static final String SUMMARY_STAGE = "STAGE";
    /** 总结类型：最终纪要 */
    private static final String SUMMARY_FINAL = "FINAL";
    /** RTC 状态：已停止 */
    private static final String RTC_STATUS_STOPPED = "STOPPED";
    /** 转写来源：会议互动（举手/表情/文字） */
    private static final String TRANSCRIPT_SOURCE_INTERACTION = "MEETING_INTERACTION";
    /** 系统自动操作人 */
    private static final String SYSTEM_OPERATOR = "system";
    /** 互动类型：举手 */
    private static final String INTERACTION_HAND = "HAND";
    /** 互动类型：表情 */
    private static final String INTERACTION_EMOJI = "EMOJI";
    /** 互动类型：文字 */
    private static final String INTERACTION_TEXT = "TEXT";
    @Autowired
    private SysUserMapper sysUserMapper;

    /** 判断状态是否允许接收 RTC 数据（ACTIVE 或 CLOSING） */
    private static boolean isActiveOrClosing(String status) {
        return STATUS_ACTIVE.equals(status) || STATUS_CLOSING.equals(status);
    }

    /** 判断是否终态（已关闭成功或失败） */
    private static boolean isTerminalStatus(String status) {
        return STATUS_CLOSED_SUCCESS.equals(status) || STATUS_CLOSE_FAILED.equals(status);
    }

    // ======================== 依赖注入 ========================

    @Autowired
    private CmsMeetingMapper meetingMapper;

    @Autowired
    @Lazy
    private ICmsMeetingRtcService meetingRtcService;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private NotifyPushService notifyPushService;

    @Autowired
    private NotifyWebSocketHandler notifyWebSocketHandler;

    @Autowired
    private CmsMeetingProperties meetingProperties;

    @Autowired
    private CmsMeetingLinkSupport meetingLinkSupport;

    @Autowired
    private CmsMeetingRoomNameGenerator roomNameGenerator;

    /** 异步任务线程池（用于关闭会议的异步分发） */
    @Autowired(required = false)
    @Qualifier("threadPoolTaskExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    /** 定时任务线程池（用于关闭会议的超时回退） */
    @Autowired(required = false)
    @Qualifier("scheduledExecutorService")
    private ScheduledExecutorService scheduledExecutorService;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestTemplate restTemplate = new RestTemplate();
    /** 临时断线任务索引，key=meetingId:userId */
    private final Map<String, ScheduledFuture<?>> pendingDisconnectTasks = new ConcurrentHashMap<String, ScheduledFuture<?>>();
    /** 临时断线令牌索引，避免取消后的旧任务误执行 */
    private final Map<String, String> pendingDisconnectTokens = new ConcurrentHashMap<String, String>();

    // ======================== 会议生命周期（公开接口） ========================

    /**
     * 生成会议链接
     * 创建房间，生成房间号用于进入会议凭
     * 会议结束房间号状态已关闭
     */
    @Override
    public AjaxResult generateMeetingLink(CmsMeetingCreateRequest request, Long currentUserId, String currentUserName) {

        // 校验字段
        meetingLinkSupport.validateGenerateMeetingLinkRequest(request);
        SysUser host = getRequiredUser(currentUserId);
        Date now = new Date();

        // 生成随机房间号
        String roomName = roomNameGenerator.generateAvailableRtcRoomName();

        CmsMeetingSession session = meetingLinkSupport.buildScheduledMeetingSession(request, host, now, currentUserName, STATUS_ACTIVE);
        session.setRtcRoomName(roomName);
        session.setPublicCode(roomName);

        String path =  getBaseUrlPath() + "/external-meeting?code=" + session.getPublicCode();

        session.setLink(path);
        session.setHostUserName( currentUserName);
        session.setHostUserId( currentUserId);
        session.setHostNickName(host.getNickName());
        session.setStatus(STATUS_NOT_STARTED);
        // 会议记录插入
        meetingMapper.insertMeetingSession(session);
        // 谁创建谁先进 - 作为已接受参会人插入
//        insertParticipant(session.getId(), session.getTitle(), host, 1, INVITE_ACCEPTED, now, now, currentUserName);
        return AjaxResult.success(meetingLinkSupport.buildGenerateMeetingLinkResult(session));
    }

    /**
     * 根据房间号查找当前进行中的房间然后返回当前数据
     * @param meetingCode
     * @return cmsMeetingDetailVo
     */
    @Override
    public AjaxResult getMeetingByCode(String meetingCode) {
        CmsMeetingSession cmsMeetingSession =   meetingMapper.selectMeetingByCode(meetingCode);

        if (cmsMeetingSession == null) {
         return AjaxResult.error("该房间已关闭");
      }
        // 判断时间范围
        String validateMeetingTime = MeetingUtils.validateMeetingTime(cmsMeetingSession);
        if(!validateMeetingTime.equals("")){
            return AjaxResult.error(validateMeetingTime);
        }

        // 查询参会人
        List<CmsMeetingParticipant> cmsMeetingParticipantList =  meetingMapper.selectMeetingParticipantListByMeetingId(cmsMeetingSession.getId());
        // 转写记录
        List<CmsMeetingTranscript> cmsMeetingTranscripts =  meetingMapper.selectMeetingTranscriptListByMeetingId(cmsMeetingSession.getId());
        // 总结记录
        List<CmsMeetingSummary> cmsMeetingSummaries =  meetingMapper.selectMeetingSummaryListByMeetingId(cmsMeetingSession.getId());

        CmsMeetingDetailVo cmsMeetingDetailVo = new CmsMeetingDetailVo();
        cmsMeetingDetailVo.setCurrentUserId(cmsMeetingSession.getHostUserId());
        // 拷贝会议信息
        cmsMeetingDetailVo.setSession(cmsMeetingSession);
        // 参会人信息
         cmsMeetingDetailVo.setParticipants(cmsMeetingParticipantList);
        // 转写记录
         cmsMeetingDetailVo.setTranscripts(cmsMeetingTranscripts);
        // 总结记录
         cmsMeetingDetailVo.setSummaries(cmsMeetingSummaries);


        return   AjaxResult.success( cmsMeetingDetailVo);
    }

    /**
     * 通过房间号进入该房间
     * @param code 房间公开码
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo enterTheRoomByCode(String code, Long currentUserId, String currentUserName) {
        // 1. 根据公开码查询会议会话，不存在则拒绝进入
        CmsMeetingSession session = meetingMapper.selectMeetingByCode(code);
        if (session == null)
        {
            throw new RuntimeException("该房间已关闭");
        }

        // 2. 校验会议状态：只有"进行中"或"未开始"的会议允许加入
        if (!(STATUS_ACTIVE.equals(session.getStatus()) || STATUS_NOT_STARTED.equals(session.getStatus()))) {
            throw new RuntimeException("会议已关闭，无法加入");
        }

        // 3. 校验会议时间是否在有效范围内（未开始 / 已结束）
        String validateMeetingTime = MeetingUtils.validateMeetingTime(session);
        if (!"".equals(validateMeetingTime))
        {
            throw new RuntimeException(validateMeetingTime);
        }

        // 4. 确保当前用户存在
        SysUser user = getRequiredUser(currentUserId);
        Date now = new Date();
        // 5. 查询当前用户是否已是该会议的参会人
        CmsMeetingParticipant participant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(session.getId(), currentUserId);
        if (participant == null)
        {

            // 5a. 首次进入：新建参会记录，状态设为已接受。并且查看当前人是否为会议创建人，如果是则把会议室状态改为进行中
            if(Objects.equals(session.getHostUserName(), currentUserName)){
                insertParticipant(session.getId(), session.getTitle(), user, 1, INVITE_ACCEPTED, now, now, currentUserName);
                session.setStatus(STATUS_ACTIVE);
                meetingMapper.updateMeetingSession(session);
            }else{
                insertParticipant(session.getId(), session.getTitle(), user, 0, INVITE_ACCEPTED, now, now, currentUserName);
            }

        }
        else if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()) || participant.getLeftAt() != null)
        {
            // 5b. 再次进入：之前是待邀请状态或已离开，更新为已接受并清除离开时间。并且查看当前人是否为会议创建人
            if(Objects.equals(session.getHostUserName(), currentUserName)){
                participant.setIsHost(1);
            }else{
                participant.setIsHost(0);
            }
            participant.setInviteStatus(INVITE_ACCEPTED);
            participant.setAcceptedAt(now);
            participant.setLeftAt(null);
            participant.setUpdateBy(currentUserName);
            participant.setUpdateTime(now);
            meetingMapper.updateMeetingParticipant(participant);
        }

        // 6. 事务提交后触发 RTC Worker 启动
        triggerRtcWorkerStartAfterCommit(session.getId(), currentUserName);
        // 7. 推送会议状态变更给所有参会人
        pushMeetingState(session.getId());
        // 8. 构建并返回会议详情
        return buildMeetingDetail(session.getId(), currentUserId);
    }

    /**
     * 创建会议
     * 主持人创建一个新会议，自动成为已接受参会人，并向邀请列表中的用户发送通知。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo createMeeting(CmsMeetingCreateRequest request, Long currentUserId, String currentUserName)
    {
        if (request == null || StringUtils.isEmpty(request.getTitle()))
        {
            throw new RuntimeException("会议标题不能为空");
        }
        // 生成随机房间号
        String roomName = roomNameGenerator.generateAvailableRtcRoomName();

        SysUser host = getRequiredUser(currentUserId);
        Date now = new Date();

        CmsMeetingSession session = meetingLinkSupport.buildScheduledMeetingSession(request, host, now, currentUserName, STATUS_ACTIVE);

        session.setRtcRoomName(roomName);
        // 会议记录插入
        meetingMapper.insertMeetingSession(session);
        // 主持人作为已接受参会人插入
        insertParticipant(session.getId(), session.getTitle(), host, 1, INVITE_ACCEPTED, now, now, currentUserName);

        // 邀请其他成员 依旧防御性代码
        List<Long> inviteUserIds = new ArrayList<>();
        if (request.getInviteUserIds() != null) {
            for (Long id : request.getInviteUserIds()) {
                if (id != null) {
                    inviteUserIds.add(id);
                }
            }
        }

        // 依旧防御性代码
        if (!inviteUserIds.isEmpty()) {
        List<SysUser> inviteUserList =   userService.selectUserByIds(inviteUserIds);
        // 兜底查询数据
        if (inviteUserList != null && !inviteUserList.isEmpty() )
            {
                for (SysUser user : inviteUserList)
                {
                    CmsMeetingParticipant participant = insertParticipant(session.getId(), session.getTitle(), user, 0, INVITE_PENDING, now, null, currentUserName);
                    pushInviteMessage(session, participant);
                }
            }
        }


        return buildMeetingDetail(session.getId(), currentUserId);
    }

    /**
     * 获取当前用户正在进行中的会议
     * 查询用户接受且会议状态为 ACTIVE 的最近一个会议。
     */
    @Override
    public CmsMeetingDetailVo getCurrentMeeting(Long currentUserId)
    {
        Long meetingId = meetingMapper.selectCurrentMeetingIdByUserId(currentUserId);
        if (meetingId == null)
        {
            return null;
        }
        clearPendingDisconnect(meetingId, currentUserId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 获取当前用户的待处理会议邀请列表
     */
    @Override
    public List<CmsMeetingPendingVo> getPendingMeetings(Long currentUserId)
    {
        return meetingMapper.selectPendingMeetingListByUserId(currentUserId);
    }

    /**
     * 接受会议邀请
     * 将用户邀请状态从 PENDING 改为 ACCEPTED，并广播会议状态变更。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo acceptMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束，无法加入");
        }
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            participant.setInviteStatus(INVITE_ACCEPTED);
            participant.setAcceptedAt(new Date());
            participant.setLeftAt(null);
            participant.setUpdateBy(currentUserName);
            participant.setUpdateTime(new Date());
            meetingMapper.updateMeetingParticipant(participant);
        }
        triggerRtcWorkerStartAfterCommit(meetingId, currentUserName);
        pushMeetingState(meetingId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    private void triggerRtcWorkerStartAfterCommit(final Long meetingId, final String currentUserName)
    {
        if (meetingId == null) {
            return;
        }
        Runnable task = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    meetingRtcService.ensureRtcWorkerStarted(meetingId, currentUserName);
                }
                catch (Exception ex)
                {
                    log.error("参会人加入后自动启动RTC失败 meetingId={}", meetingId, ex);
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive())
        {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
            {
                @Override
                public void afterCommit()
                {
                    task.run();
                }
            });
            return;
        }
        task.run();
    }

    /**
     * 拒绝会议邀请
     * 将用户邀请状态改为 DECLINED，已接受用户不可拒绝。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo declineMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束，无法拒绝");
        }
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        if (INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            throw new RuntimeException("你已加入会议，请直接退出会议");
        }
        if (!INVITE_DECLINED.equals(participant.getInviteStatus()))
        {
            participant.setInviteStatus(INVITE_DECLINED);
            participant.setUpdateBy(currentUserName);
            participant.setUpdateTime(new Date());
            meetingMapper.updateMeetingParticipant(participant);
        }
        pushMeetingState(meetingId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 邀请新成员加入会议
     * 仅主持人可操作，对已在会议中的用户跳过，新用户发送邀请通知。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo inviteParticipants(Long meetingId, CmsMeetingInviteRequest request, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束，无法继续邀请成员");
        }
        if (!Objects.equals(session.getHostUserId(), currentUserId))
        {
            throw new RuntimeException("只有主持人可以邀请成员");
        }
        if (request == null || request.getInviteUserIds() == null || request.getInviteUserIds().isEmpty())
        {
            throw new RuntimeException("请选择要邀请的成员");
        }

        Date now = new Date();
        Set<Long> inviteUserIds = new LinkedHashSet<Long>(request.getInviteUserIds());
        inviteUserIds.remove(currentUserId);

        for (Long inviteUserId : inviteUserIds)
        {
            if (inviteUserId == null)
            {
                continue;
            }
            SysUser inviteUser = userService.selectUserById(inviteUserId);
            if (inviteUser == null)
            {
                continue;
            }

            CmsMeetingParticipant participant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(meetingId, inviteUserId);
            if (participant == null)
            {
                // 新参会人
                participant = insertParticipant(session.getId(), session.getTitle(), inviteUser, 0, INVITE_PENDING, now, null, currentUserName);
                pushInviteMessage(session, participant);
                continue;
            }
            if (INVITE_ACCEPTED.equals(participant.getInviteStatus()) || INVITE_PENDING.equals(participant.getInviteStatus()))
            {
                continue;
            }
            // 重新激活已离开/已拒绝的参会人
            participant.setMeetingTitle(session.getTitle());
            participant.setUserName(inviteUser.getUserName());
            participant.setNickName(inviteUser.getNickName());
            participant.setIsHost(0);
            participant.setInviteStatus(INVITE_PENDING);
            participant.setInviteSentAt(now);
            participant.setAcceptedAt(null);
            participant.setLeftAt(null);
            participant.setUpdateBy(currentUserName);
            participant.setUpdateTime(now);
            meetingMapper.updateMeetingParticipant(participant);
            pushInviteMessage(session, participant);
        }

        pushMeetingState(meetingId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 发送互动消息（举手/表情/文字）
     * 将互动记录作为转写的一部分持久化，并推送实时互动气泡和实时总结。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingInteractionVo sendInteraction(Long meetingId, CmsMeetingInteractionRequest request, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束，无法发送互动");
        }

        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            throw new RuntimeException("请先加入会议后再发送互动");
        }
        if (request == null || StringUtils.isEmpty(request.getInteractionType()))
        {
            throw new RuntimeException("互动类型不能为空");
        }

        String interactionType = StringUtils.trim(request.getInteractionType()).toUpperCase(Locale.ROOT);
        String content = StringUtils.trim(request.getContent());
        if (!INTERACTION_HAND.equals(interactionType)
                && !INTERACTION_EMOJI.equals(interactionType)
                && !INTERACTION_TEXT.equals(interactionType))
        {
            throw new RuntimeException("不支持的互动类型");
        }
        if (StringUtils.isEmpty(content))
        {
            throw new RuntimeException("互动内容不能为空");
        }

        Date now = new Date();
        String displayName = resolveParticipantDisplayName(participant, currentUserName);
        String transcriptText = buildInteractionTranscriptText(interactionType, content);

        // 互动作为转写记录持久化
        CmsMeetingTranscript transcript = new CmsMeetingTranscript();
        transcript.setMeetingId(meetingId);
        transcript.setParticipantId(participant.getId());
        transcript.setUserId(participant.getUserId());
        transcript.setDisplayName(displayName);
        transcript.setTranscriptText(transcriptText);
        transcript.setAudioStartedAt(now);
        transcript.setAudioEndedAt(now);
        transcript.setChunkStartedAt(now);
        transcript.setChunkEndedAt(now);
        transcript.setSourceType(TRANSCRIPT_SOURCE_INTERACTION);
        transcript.setCreateBy(currentUserName);
        transcript.setCreateTime(now);
        meetingMapper.insertMeetingTranscript(transcript);

        pushMeetingTranscript(transcript);
        CmsMeetingInteractionVo interaction = buildMeetingInteraction(
                meetingId, participant.getUserId(), displayName, interactionType, content, transcriptText, now);
        pushMeetingInteraction(interaction);
//        tryPushLiveSummary(session);
//        tryCreateStageSummary(session, currentUserName);
        return interaction;
    }

    /**
     * 获取会议详情
     * 验证用户在当前会议中后返回完整详情。
     */
    @Override
    public CmsMeetingDetailVo getMeetingDetail(Long meetingId, Long currentUserId)
    {
        getRequiredParticipant(meetingId, currentUserId);
        clearPendingDisconnect(meetingId, currentUserId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 离开会议
     * 普通成员标记为 LEFT 状态；主持人调用 stopMeeting 结束会议。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo leaveMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        // 主持人离开等于结束会议
        if (Objects.equals(session.getHostUserId(), currentUserId) || Integer.valueOf(1).equals(participant.getIsHost()))
        {
            return stopMeeting(meetingId, currentUserId, currentUserName);
        }

        if (!INVITE_LEFT.equals(participant.getInviteStatus()))
        {
            participant.setInviteStatus(INVITE_LEFT);
            participant.setLeftAt(new Date());
            participant.setUpdateBy(currentUserName);
            participant.setUpdateTime(new Date());
            meetingMapper.updateMeetingParticipant(participant);
        }

        pushMeetingState(meetingId);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 断线重连处理
     * 标记当前用户离开，如无其他在线参会人则关闭会议；主持人掉线时自动转移主持权限。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo disconnectMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        getRequiredParticipant(meetingId, currentUserId);
        if (isTerminalStatus(session.getStatus()))
        {
            return buildMeetingDetail(meetingId, currentUserId);
        }
        schedulePendingDisconnect(meetingId, currentUserId, currentUserName);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 清理当前用户的临时断线任务
     * 用户刷新后重新进入会议时，取消延迟离会判定。
     */
    @Override
    public void clearPendingDisconnect(Long meetingId, Long currentUserId)
    {
        if (meetingId == null || currentUserId == null)
        {
            return;
        }
        String taskKey = buildPendingDisconnectKey(meetingId, currentUserId);
        pendingDisconnectTokens.remove(taskKey);
        ScheduledFuture<?> future = pendingDisconnectTasks.remove(taskKey);
        if (future != null)
        {
            future.cancel(false);
        }
    }

    /**
     * 结束会议（主持人操作）
     * 仅 ACTIVE 状态可结束；先写入 CLOSING 状态（用户立即看到反馈），
     * 然后通过线程池异步执行 Worker 停止和最终纪要生成。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo stopMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!Objects.equals(session.getHostUserId(), currentUserId))
        {
            throw new RuntimeException("只有主持人可以结束会议");
        }
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议不处于进行中状态，无法结束");
        }
        // 第一步：快速写入 CLOSING 状态，HTTP 立即返回
        closeMeetingImmediately(session, currentUserId, currentUserName);
        // 第二步：异步分发 Worker 停止和最终关闭流程
        dispatchAsyncStopMeetingPipeline(meetingId, currentUserName);
        return buildMeetingDetail(meetingId, currentUserId);
    }

    /**
     * 解散会议（管理员强制操作）
     * 先通知 Worker 停止，再执行系统关闭流程。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo dismissMeeting(Long meetingId, Long currentUserId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (isTerminalStatus(session.getStatus()))
        {
            return buildMeetingDetail(meetingId, currentUserId);
        }

        stopRtcWorkerQuietly(meetingId);
        CmsMeetingDetailVo detail = finalizeMeetingBySystem(meetingId, currentUserName);
        detail.setCurrentUserId(currentUserId);
        return detail;
    }

    // ======================== 屏幕共享 ========================

    /**
     * 开始屏幕共享
     * 仅 ACTIVE 状态可操作，通过 DB 行级锁实现单共享者并发控制。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startScreenShare(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议不处于进行中状态，无法开始共享");
        }
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            throw new RuntimeException("请先加入会议");
        }
        Date now = new Date();
        int updated = meetingMapper.tryStartScreenShare(
                meetingId,
                currentUserId,
                "user-" + currentUserId,
                now,
                currentUserName,
                now);
        if (updated <= 0)
        {
            throw new RuntimeException("当前已有其他参会者正在共享屏幕");
        }
        pushMeetingScreenShareState(meetingId);
    }

    /**
     * 停止屏幕共享
     * 仅共享者本人或主持人可操作。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stopScreenShare(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (session.getCurrentShareUserId() == null)
        {
            return;
        }
        if (!Objects.equals(session.getCurrentShareUserId(), currentUserId)
                && !Objects.equals(session.getHostUserId(), currentUserId))
        {
            throw new RuntimeException("只有共享者或主持人可以停止屏幕共享");
        }
        int updated = meetingMapper.clearScreenShare(meetingId, session.getCurrentShareUserId(), currentUserName, new Date());
        if (updated <= 0)
        {
            throw new RuntimeException("屏幕共享状态已变更，请刷新后重试");
        }
        pushMeetingScreenShareState(meetingId);
    }

    // ======================== 摄像头 ========================

    /**
     * 开启摄像头
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startCamera(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议不处于进行中状态，无法开始共享");
        }
        CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
        if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()))
        {
            throw new RuntimeException("请先加入会议");
        }
        // ,拼接 id 查看自己是否在里面
        String cameraUserIds = session.getCameraUserIds();

        boolean inCamera = StringUtils.isNotEmpty(cameraUserIds)
                && ("," + cameraUserIds + ",").contains("," + getUserId() + ",");

        if (inCamera)
        {
            throw new RuntimeException("当前已开启摄像头");
        }

        // 更新摄像头列表
        session.setCameraUserIds(StringUtils.isEmpty(cameraUserIds)
                ? currentUserId.toString()
                : cameraUserIds + "," + currentUserId);

        meetingMapper.updateMeetingSession(session);
        pushMeetingCameraState(meetingId);
    }

    /**
     * 停止屏幕共享
     * 仅共享者本人或主持人可操作。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stopCamera(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (session.getCameraUserIds() == null)
        {
            return;
        }
        // 从逗号分隔列表中移除当前用户 ID
        String cameraUserIds = session.getCameraUserIds();
        if (StringUtils.isNotEmpty(cameraUserIds)) {
            String updated = Arrays.stream(cameraUserIds.split(","))
                    .filter(id -> StringUtils.isNotEmpty(id) && !id.equals(currentUserId.toString()))
                    .collect(Collectors.joining(","));
            session.setCameraUserIds(updated);
        }

        int updated = meetingMapper.updateMeetingSession(session);
        if (updated <= 0)
        {
            throw new RuntimeException("摄像头状态已变更，请刷新后重试");
        }
        pushMeetingCameraState(meetingId);
    }



    // ======================== 异步关闭流程 ========================

    /**
     * 定时扫描无人在线的会议。
     * 这里沿用当前参会状态语义：没有 ACCEPTED 参会人，且最后离开时间超过配置分钟数才自动关闭。
     */
    @Scheduled(
            fixedDelayString = "${meeting.idle-close-scan-delay-ms:60000}",
            initialDelayString = "${meeting.idle-close-scan-initial-delay-ms:60000}")
    public void closeIdleMeetings()
    {
        Integer idleCloseMinutes = meetingProperties.getIdleCloseMinutes();
        if (idleCloseMinutes == null || idleCloseMinutes <= 0)
        {
            return;
        }
        Date idleBefore = new Date(System.currentTimeMillis() - idleCloseMinutes.longValue() * 60L * 1000L);
        List<CmsMeetingSession> sessions = meetingMapper.selectIdleActiveMeetingSessions(idleBefore);
        if (sessions == null || sessions.isEmpty())
        {
            return;
        }
        for (CmsMeetingSession session : sessions)
        {
            if (session == null || session.getId() == null)
            {
                continue;
            }
            try
            {
                if (transactionTemplate != null)
                {
                    transactionTemplate.execute(status -> {
                        closeIdleMeetingIfStillIdle(session.getId(), idleBefore);
                        return null;
                    });
                    continue;
                }
                closeIdleMeetingIfStillIdle(session.getId(), idleBefore);
            }
            catch (Exception ex)
            {
                log.error("无人会议自动关闭失败 meetingId={}", session.getId(), ex);
            }
        }
    }

    /** 二次校验并关闭仍然无人在线的会议 */
    protected void closeIdleMeetingIfStillIdle(Long meetingId, Date idleBefore)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            return;
        }
        List<CmsMeetingParticipant> participants = meetingMapper.selectMeetingParticipantListByMeetingId(meetingId);
        if (findNextAcceptedParticipant(participants, null) != null)
        {
            return;
        }
        Date lastLeftAt = findLastLeftAt(participants);
        if (lastLeftAt == null || lastLeftAt.after(idleBefore))
        {
            return;
        }
        if (session.getCurrentShareUserId() != null)
        {
            meetingMapper.clearScreenShare(meetingId, session.getCurrentShareUserId(), SYSTEM_OPERATOR, new Date());
        }
        log.info("无人会议自动关闭触发 meetingId={}, idleBefore={}", meetingId, idleBefore);
        closeMeetingImmediately(session, null, SYSTEM_OPERATOR);
        dispatchAsyncStopMeetingPipeline(meetingId, SYSTEM_OPERATOR);
    }

    /**
     * 异步分发会议关闭流水线
     * 通过线程池执行：停止 Worker → 延迟回退检查 → 生成最终纪要。
     */
    protected void dispatchAsyncStopMeetingPipeline(final Long meetingId, final String currentUserName)
    {
        Runnable task = () -> handleAsyncStopMeetingPipeline(meetingId, currentUserName);
        if (threadPoolTaskExecutor != null)
        {
            threadPoolTaskExecutor.execute(task);
            return;
        }
        task.run();
    }

    /** 异步关闭步骤：停止 Worker 并安排回退 */
    protected void handleAsyncStopMeetingPipeline(Long meetingId, String currentUserName)
    {
        stopRtcWorkerQuietly(meetingId);
        scheduleStopMeetingFallbackFinalize(meetingId, currentUserName);
    }

    /**
     * 安排关闭回退定时任务
     * 若 Worker 回调在配置的超时时间内未到达，兜底执行关闭。
     */
    protected void scheduleStopMeetingFallbackFinalize(final Long meetingId, final String currentUserName)
    {
        final long delaySeconds = meetingProperties.getCloseTimeoutSeconds() != null
                ? meetingProperties.getCloseTimeoutSeconds().longValue()
                : STOP_MEETING_FALLBACK_DELAY_SECONDS;
        Runnable task = () -> fallbackFinalizeMeetingIfStillActive(meetingId, currentUserName);
        if (scheduledExecutorService != null)
        {
            scheduledExecutorService.schedule(task, delaySeconds, TimeUnit.SECONDS);
            return;
        }
        task.run();
    }

    /**
     * 回退兜底：如果会议仍处于 CLOSING 状态（Worker 未回调），
     * 主动标记为 CLOSE_FAILED 防止会议永远卡在关闭中。
     */
    protected void fallbackFinalizeMeetingIfStillActive(Long meetingId, String currentUserName)
    {
        try
        {
            CmsMeetingSession session = getRequiredSession(meetingId);
            if (hasFinalSummary(session, meetingId))
            {
                return;
            }
            if (isTerminalStatus(session.getStatus()))
            {
                return;
            }
            log.warn("会议结束补偿触发，Worker 停止回调未及时到达 meetingId={}", meetingId);
            if (STATUS_CLOSING.equals(session.getStatus()))
            {
                Date now = new Date();
                session.setStatus(STATUS_CLOSE_FAILED);
                session.setClosedAt(now);
                session.setCloseResult("CLOSE_FAILED");
                session.setLastError("Worker 停止回调超时");
                session.setRtcStatus(RTC_STATUS_STOPPED);
                session.setRtcStoppedAt(session.getRtcStoppedAt() == null ? now : session.getRtcStoppedAt());
                session.setUpdateBy(currentUserName);
                session.setUpdateTime(now);
                meetingMapper.updateMeetingSession(session);
                pushMeetingStateChanged(buildMeetingDetail(meetingId, null));
                return;
            }
            finalizeMeetingBySystem(meetingId, currentUserName);
        }
        catch (Exception ex)
        {
            log.error("会议结束补偿失败 meetingId={}", meetingId, ex);
        }
    }

    // ======================== 系统关闭与归档 ========================

    /**
     * 系统自动完成会议关闭
     * 确保最终纪要存在 → 更新 session 摘要 → 写 CLOSED_SUCCESS → 推送。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo finalizeMeetingBySystem(Long meetingId, String currentUserName)
    {
        CmsMeetingSession session = getRequiredSession(meetingId);
        CmsMeetingSummary finalSummary = meetingMapper.selectFinalMeetingSummaryByMeetingId(meetingId);
        boolean summaryGenerated = false;
        boolean meetingClosed = false;
        boolean sessionSummaryPatched = false;

        // 没有最终纪要则生成
        if (finalSummary == null)
        {
            finalSummary = ensureFinalSummary(session, currentUserName);
            summaryGenerated = true;
            session = getRequiredSession(meetingId);
        }

        // 将纪要文本回填到 session 表方便查询
        if (finalSummary != null && StringUtils.isEmpty(session.getFinalSummary()))
        {
            session.setFinalSummary(finalSummary.getSummaryText());
            session.setUpdateBy(currentUserName);
            session.setUpdateTime(new Date());
            meetingMapper.updateMeetingSession(session);
            sessionSummaryPatched = true;
            session = getRequiredSession(meetingId);
        }

        // 非终态则标记为 CLOSED_SUCCESS
        if (!isTerminalStatus(session.getStatus()))
        {
            Date now = new Date();
            session.setStatus(STATUS_CLOSED_SUCCESS);
            session.setEndedAt(session.getEndedAt() == null ? now : session.getEndedAt());
            session.setFinalSummary(finalSummary == null ? session.getFinalSummary() : finalSummary.getSummaryText());
            session.setClosedAt(now);
            session.setCloseResult("CLOSED_SUCCESS");
            if (session.getCloseTraceId() == null)
            {
                session.setCloseTraceId(generateCloseTraceId(session.getId()));
            }
            session.setRtcStatus(RTC_STATUS_STOPPED);
            session.setRtcStoppedAt(session.getRtcStoppedAt() == null ? now : session.getRtcStoppedAt());
            session.setUpdateBy(currentUserName);
            session.setUpdateTime(now);
            meetingMapper.updateMeetingSession(session);
            meetingClosed = true;
        }



        CmsMeetingDetailVo detail = buildMeetingDetail(meetingId, null);
        if (summaryGenerated || meetingClosed || sessionSummaryPatched)
        {
            pushMeetingFinalSummary(detail);
            sendFinalSummaryToDingTalk(detail);
        }
        if (meetingClosed)
        {
            pushMeetingClosed(detail);
        }
        return detail;
    }

    // ======================== 音频上传与转写 ========================

    /**
     * 上传音频并转写
     * 用户手动上传音频文件，由后端调用小米 ASR 进行离线转写。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingTranscript uploadMeetingAudio(Long meetingId, MultipartFile file, Long speakerUserId, String speakerDisplayName,
                                                   Long audioStartedAtMs, Long audioEndedAtMs, Long currentUserId, String currentUserName) throws IOException
    {
        if (file == null || file.isEmpty())
        {
            throw new RuntimeException("音频文件不能为空");
        }
        CmsMeetingSession session = getRequiredSession(meetingId);
        if (!STATUS_ACTIVE.equals(session.getStatus()))
        {
            throw new RuntimeException("会议已结束，不能继续上传音频");
        }
        CmsMeetingParticipant operatorParticipant = getRequiredParticipant(meetingId, currentUserId);
        if (!INVITE_ACCEPTED.equals(operatorParticipant.getInviteStatus()))
        {
            throw new RuntimeException("请先加入会议");
        }

        CmsMeetingParticipant speakerParticipant = resolveSpeakerParticipant(meetingId, speakerUserId, operatorParticipant);
        String transcriptText = transcribeAudio(file);
        if (StringUtils.isEmpty(transcriptText))
        {
            return null;
        }

        CmsMeetingTranscript transcript = new CmsMeetingTranscript();
        transcript.setMeetingId(meetingId);
        transcript.setParticipantId(speakerParticipant == null ? null : speakerParticipant.getId());
        transcript.setUserId(speakerParticipant == null ? currentUserId : speakerParticipant.getUserId());
        transcript.setDisplayName(resolveDisplayName(speakerParticipant, speakerDisplayName, currentUserName));
        transcript.setTranscriptText(transcriptText.trim());
        transcript.setAudioStartedAt(toDate(audioStartedAtMs));
        transcript.setAudioEndedAt(toDate(audioEndedAtMs));
        transcript.setCreateBy(currentUserName);
        transcript.setCreateTime(new Date());
        meetingMapper.insertMeetingTranscript(transcript);

        pushMeetingTranscript(transcript);
        tryCreateStageSummary(session, currentUserName);
        return transcript;
    }

    /**
     * 重新发送最终纪要
     * 已有纪要直接推钉钉，未生成则触发系统关闭流程。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CmsMeetingDetailVo resendFinalSummary(Long meetingId, Long currentUserId, String currentUserName)
    {
        getRequiredParticipant(meetingId, currentUserId);
        CmsMeetingSession session = getRequiredSession(meetingId);
        CmsMeetingSummary finalSummary = meetingMapper.selectFinalMeetingSummaryByMeetingId(meetingId);
        if (finalSummary == null || StringUtils.isEmpty(session.getFinalSummary()))
        {
            if (!Objects.equals(session.getHostUserId(), currentUserId))
            {
                throw new RuntimeException("最终纪要尚未生成，请联系主持人补发");
            }
            if (STATUS_ACTIVE.equals(session.getStatus()))
            {
                stopRtcWorkerQuietly(meetingId);
            }
            finalizeMeetingBySystem(meetingId, currentUserName);
            return buildMeetingDetail(meetingId, currentUserId);
        }
        CmsMeetingDetailVo detail = buildMeetingDetail(meetingId, currentUserId);
        sendFinalSummaryToDingTalk(detail);
        return detail;
    }

    // ======================== 参会人管理（私有） ========================

    /** 插入参会人记录 */
    private CmsMeetingParticipant insertParticipant(Long meetingId, String meetingTitle, SysUser user, Integer isHost, String inviteStatus,
                                                    Date inviteSentAt, Date acceptedAt, String currentUserName)
    {
        CmsMeetingParticipant participant = new CmsMeetingParticipant();
        participant.setMeetingId(meetingId);
        participant.setMeetingTitle(meetingTitle);
        participant.setUserId(Long.valueOf(String.valueOf(user.getUserId())));
        participant.setUserName(user.getUserName());
        participant.setNickName(user.getNickName());
        participant.setIsHost(isHost);
        participant.setInviteStatus(inviteStatus);
        participant.setInviteSentAt(inviteSentAt);
        participant.setAcceptedAt(acceptedAt);
        participant.setCreateBy(currentUserName);
        participant.setCreateTime(new Date());
        participant.setUpdateBy(currentUserName);
        participant.setUpdateTime(new Date());
        meetingMapper.insertMeetingParticipant(participant);
        return participant;
    }

    /** 推送会议邀请通知到指定用户 */
    private void pushInviteMessage(CmsMeetingSession session, CmsMeetingParticipant participant)
    {
        WsMessage message = new WsMessage();
        message.setType("notice");
        message.setTitle("会议邀请");
        message.setText(resolveHostDisplayName(session) + " 邀请你加入会议《" + session.getTitle() + "》");
        message.setPath("/meeting-assistant");
        Map<String, String> params = new HashMap<String, String>();
        params.put("meetingId", String.valueOf(session.getId()));
        message.setParams(params);
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("meetingId", session.getId());
        data.put("title", session.getTitle());
        data.put("hostUserId", session.getHostUserId());
        data.put("hostUserName", session.getHostUserName());
        data.put("hostNickName", session.getHostNickName());
        data.put("startedAt", session.getStartedAt());
        data.put("inviteSentAt", participant.getInviteSentAt());
        data.put("inviteStatus", participant.getInviteStatus());
        message.setData(data);
        notifyPushService.pushToUser(participant.getUserId(), message);
    }

    /**
     * 广播会议状态更新（meeting_state 事件）
     * 前端用于刷新参会人列表、状态栏等信息。
     */
    private void pushMeetingState(Long meetingId)
    {
        CmsMeetingDetailVo detail = buildMeetingDetail(meetingId, null);
        sendMeetingEvent(meetingId, "meeting_state", "会议状态更新", detail);
    }

    /**
     * 快速关闭：写入 CLOSING 状态并记录关闭元数据
     * 此方法在 stopMeeting 的事务内同步执行，确保 HTTP 立即返回。
     */
    private void closeMeetingImmediately(CmsMeetingSession session, Long currentUserId, String currentUserName)
    {
        Date now = new Date();
        session.setStatus(STATUS_CLOSING);
        if (session.getEndedAt() == null)
        {
            session.setEndedAt(now);
        }
        session.setClosingStartedAt(now);
        session.setCloseRequestedBy(currentUserName);
        session.setCloseTraceId(generateCloseTraceId(session.getId()));
        session.setUpdateBy(currentUserName);
        session.setUpdateTime(now);
        meetingMapper.updateMeetingSession(session);

        CmsMeetingDetailVo detail = buildMeetingDetail(session.getId(), currentUserId);
        pushMeetingStateChanged(detail);
    }

    /**
     * 生成关闭链路追踪 ID
     * 格式：close-{meetingId}-{timestamp}-{uuid前8位}
     */
    private String generateCloseTraceId(Long meetingId) {
        return "close-" + meetingId + "-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** 检查会议是否已有最终纪要（DB 或 session 缓存） */
    private boolean hasFinalSummary(CmsMeetingSession session, Long meetingId)
    {
        return StringUtils.isNotEmpty(session.getFinalSummary())
                || meetingMapper.selectFinalMeetingSummaryByMeetingId(meetingId) != null;
    }

    /** 判断参与者是否为当前主持人 */
    private boolean isHostParticipant(CmsMeetingSession session, CmsMeetingParticipant participant)
    {
        return Objects.equals(session.getHostUserId(), participant.getUserId())
                || Integer.valueOf(1).equals(participant.getIsHost());
    }

    /** 标记参会人已离开 */
    private void markParticipantLeft(CmsMeetingParticipant participant, String currentUserName)
    {
        if (INVITE_LEFT.equals(participant.getInviteStatus()) && Integer.valueOf(0).equals(participant.getIsHost()))
        {
            return;
        }
        participant.setInviteStatus(INVITE_LEFT);
        participant.setIsHost(0);
        participant.setLeftAt(new Date());
        participant.setUpdateBy(currentUserName);
        participant.setUpdateTime(new Date());
        meetingMapper.updateMeetingParticipant(participant);
    }

    /** 生成临时断线任务 key */
    private String buildPendingDisconnectKey(Long meetingId, Long currentUserId)
    {
        return meetingId + ":" + currentUserId;
    }

    /** 安排临时断线宽限任务 */
    private void schedulePendingDisconnect(Long meetingId, Long currentUserId, String currentUserName)
    {
        clearPendingDisconnect(meetingId, currentUserId);
        String taskKey = buildPendingDisconnectKey(meetingId, currentUserId);
        String taskToken = UUID.randomUUID().toString();
        pendingDisconnectTokens.put(taskKey, taskToken);
        Runnable task = () -> finalizePendingDisconnect(taskKey, taskToken, meetingId, currentUserId, currentUserName);
        if (scheduledExecutorService != null)
        {
            ScheduledFuture<?> future = scheduledExecutorService.schedule(
                    task,
                    DISCONNECT_GRACE_PERIOD_MINUTES,
                    TimeUnit.MINUTES);
            pendingDisconnectTasks.put(taskKey, future);
            return;
        }
        finalizePendingDisconnect(taskKey, taskToken, meetingId, currentUserId, currentUserName);
    }

    /** 执行临时断线补偿：5 分钟未重连则按真正离会处理 */
    private void finalizePendingDisconnect(String taskKey, String taskToken, Long meetingId, Long currentUserId, String currentUserName)
    {
        if (!Objects.equals(taskToken, pendingDisconnectTokens.get(taskKey)))
        {
            return;
        }
        if (transactionTemplate != null)
        {
            transactionTemplate.execute(status -> {
                finalizePendingDisconnectInternal(taskKey, taskToken, meetingId, currentUserId, currentUserName);
                return null;
            });
            return;
        }
        finalizePendingDisconnectInternal(taskKey, taskToken, meetingId, currentUserId, currentUserName);
    }

    /** 断线宽限到期后的真正离会逻辑 */
    private void finalizePendingDisconnectInternal(String taskKey, String taskToken, Long meetingId, Long currentUserId, String currentUserName)
    {
        if (!Objects.equals(taskToken, pendingDisconnectTokens.get(taskKey)))
        {
            return;
        }
        pendingDisconnectTokens.remove(taskKey);
        pendingDisconnectTasks.remove(taskKey);
        try
        {
            CmsMeetingSession session = getRequiredSession(meetingId);
            if (isTerminalStatus(session.getStatus()))
            {
                return;
            }
            CmsMeetingParticipant participant = getRequiredParticipant(meetingId, currentUserId);
            if (!INVITE_ACCEPTED.equals(participant.getInviteStatus()) && !isHostParticipant(session, participant))
            {
                return;
            }

            clearScreenShareIfOwnedByParticipant(session, meetingId, currentUserId, currentUserName);
            markParticipantLeft(participant, currentUserName);

            List<CmsMeetingParticipant> participants = meetingMapper.selectMeetingParticipantListByMeetingId(meetingId);
            CmsMeetingParticipant nextHost = findNextAcceptedParticipant(participants, currentUserId);
            if (isHostParticipant(session, participant))
            {
                if (nextHost == null)
                {
                    closeMeetingImmediately(session, currentUserId, currentUserName);
                    dispatchAsyncStopMeetingPipeline(meetingId, currentUserName);
                    return;
                }
                nextHost.setIsHost(1);
                nextHost.setUpdateBy(currentUserName);
                nextHost.setUpdateTime(new Date());
                meetingMapper.updateMeetingParticipant(nextHost);

                session.setHostUserId(nextHost.getUserId());
                session.setHostUserName(nextHost.getUserName());
                session.setHostNickName(nextHost.getNickName());
                session.setUpdateBy(currentUserName);
                session.setUpdateTime(new Date());
                meetingMapper.updateMeetingSession(session);

                pushMeetingState(meetingId);
                return;
            }

            if (findNextAcceptedParticipant(participants, null) == null)
            {
                closeMeetingImmediately(session, currentUserId, currentUserName);
                dispatchAsyncStopMeetingPipeline(meetingId, currentUserName);
                return;
            }

            pushMeetingState(meetingId);
        }
        catch (Exception ex)
        {
            log.error("断线宽限补偿失败 meetingId={} userId={}", meetingId, currentUserId, ex);
        }
    }

    /** 断线用户是共享者时清空共享状态并广播 */
    private void clearScreenShareIfOwnedByParticipant(CmsMeetingSession session, Long meetingId, Long currentUserId, String currentUserName)
    {
        if (session.getCurrentShareUserId() == null || !Objects.equals(session.getCurrentShareUserId(), currentUserId))
        {
            return;
        }
        int updated = meetingMapper.clearScreenShare(meetingId, currentUserId, currentUserName, new Date());
        if (updated > 0)
        {
            pushMeetingScreenShareState(meetingId);
        }
    }

    /** 查找下一个可接管主持权限的在线参会人 */
    private CmsMeetingParticipant findNextAcceptedParticipant(List<CmsMeetingParticipant> participants, Long excludeUserId)
    {
        if (participants == null || participants.isEmpty())
        {
            return null;
        }
        for (CmsMeetingParticipant item : participants)
        {
            if (!INVITE_ACCEPTED.equals(item.getInviteStatus()))
            {
                continue;
            }
            if (excludeUserId != null && Objects.equals(excludeUserId, item.getUserId()))
            {
                continue;
            }
            return item;
        }
        return null;
    }

    /** 获取会议最后一位参会人的离开时间 */
    private Date findLastLeftAt(List<CmsMeetingParticipant> participants)
    {
        Date lastLeftAt = null;
        if (participants == null || participants.isEmpty())
        {
            return null;
        }
        for (CmsMeetingParticipant item : participants)
        {
            if (item == null || item.getLeftAt() == null)
            {
                continue;
            }
            if (lastLeftAt == null || item.getLeftAt().after(lastLeftAt))
            {
                lastLeftAt = item.getLeftAt();
            }
        }
        return lastLeftAt;
    }

    // ======================== WebSocket 推送 ========================

    /** 推送转写更新（final transcript） */
    private void pushMeetingTranscript(CmsMeetingTranscript transcript)
    {
        sendMeetingEvent(transcript.getMeetingId(), "meeting_transcript", "会议转写更新", transcript);
    }

    /** 推送互动消息（举手/表情/文字气泡） */
    private void pushMeetingInteraction(CmsMeetingInteractionVo interaction)
    {
        sendMeetingEvent(interaction.getMeetingId(), "meeting_interaction", "会议互动消息", interaction);
    }

    /** 推送阶段总结 */
    private void pushMeetingStageSummary(CmsMeetingSummary summary)
    {
        sendMeetingEvent(summary.getMeetingId(), "meeting_stage_summary", "会议阶段总结", summary);
    }

    /** 推送最终纪要（含完整会议详情） */
    private void pushMeetingFinalSummary(CmsMeetingDetailVo detail)
    {
        if (detail != null && detail.getSession() != null)
        {
            sendMeetingEvent(detail.getSession().getId(), "meeting_final_summary", "会议最终纪要", detail);
        }
    }

    /**
     * 推送会议状态变更（meeting_state_changed 事件）
     * 用于前端实时响应关闭中/已关闭等状态切换，控制恢复入口显隐。
     */
    private void pushMeetingStateChanged(CmsMeetingDetailVo detail)
    {
        if (detail != null && detail.getSession() != null)
        {
            sendMeetingEvent(detail.getSession().getId(), "meeting_state_changed", "会议状态变更", detail);
        }
    }

    /** 推送会议已关闭通知 */
    private void pushMeetingClosed(CmsMeetingDetailVo detail)
    {
        if (detail != null && detail.getSession() != null)
        {
            sendMeetingEvent(detail.getSession().getId(), "meeting_closed", "会议已结束", detail);
        }
    }

    /**
     * 推送屏幕共享状态变更
     * 包含当前共享者信息，前端据此控制共享按钮可用性。
     */
    private void pushMeetingScreenShareState(Long meetingId)
    {
        CmsMeetingSession session = meetingMapper.selectMeetingSessionById(meetingId);
        if (session == null) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("meetingId", meetingId);
        data.put("shareActive", session.getCurrentShareUserId() != null);
        data.put("sharerUserId", session.getCurrentShareUserId());
        data.put("sharerIdentity", session.getCurrentShareIdentity());
        data.put("shareStartedAt", session.getCurrentShareStartedAt());
        sendMeetingEvent(meetingId, "meeting_screen_share_state", "屏幕共享状态变更", data);
    }


    /**
     * 推送摄像头状态变更
     * 包含当前共享者信息，前端据此控制摄像头可用性，以及渲染多少。
     */
    private void pushMeetingCameraState(Long meetingId)
    {
        CmsMeetingSession session = meetingMapper.selectMeetingSessionById(meetingId);
        Map<String, Object> data = new LinkedHashMap<>();
            if (session == null) return;
            // 查询打开摄像头的用户信息
        List<SysUser> cameraUsers = new ArrayList<>();
        if (StringUtils.isNotEmpty(session.getCameraUserIds())) {
            List<Long> userIds = Arrays.stream(session.getCameraUserIds().split(","))
                    .filter(StringUtils::isNotEmpty)
                    .map(Long::valueOf)
                    .collect(Collectors.toList());
            if (!userIds.isEmpty()) {
                cameraUsers = userService.selectUserByIds(userIds);
                data.put("cameraUsers", cameraUsers);
            }
        }

        data.put("meetingId", meetingId);
        data.put("cameraActive", StringUtils.isNotEmpty(session.getCameraUserIds()));
        data.put("cameraUserIds", session.getCameraUserIds());

//        data.put("cameraIdentity", session.getCurrentShareIdentity());
//        data.put("cameraStartedAt", session.getCurrentShareStartedAt());
        sendMeetingEvent(meetingId, "meeting_screen_camera_state", "摄像头状态变更", data);
    }

    
    /** 通知 Worker 停止（失败不抛异常，异步兜底会处理） */
    private void stopRtcWorkerQuietly(Long meetingId)
    {
        try
        {
            String workerUrl = meetingProperties.getRtcWorkerBaseUrl() + "/internal/meetings/stop";
            Map<String, Object> requestBody = new LinkedHashMap<String, Object>();
            requestBody.put("meetingId", meetingId);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Bearer " + meetingProperties.getRtcWorkerInternalToken());
            HttpEntity<String> entity = new HttpEntity<String>(objectMapper.writeValueAsString(requestBody), headers);
            restTemplate.postForEntity(workerUrl, entity, String.class);
        }
        catch (Exception ex)
        {
            log.warn("结束会议时停止 RTC Worker 失败 meetingId={}", meetingId, ex);
        }
    }

    /**
     * 向会议全体已接受参会人发送 WebSocket 事件
     * @param meetingId 会议ID
     * @param type 事件类型（meeting_state / r 等）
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

    // ======================== 详情构建 ========================

    /**
     * 构建会议详情 VO
     * 聚合 session / participants / transcripts / summaries 四个维度。
     */
    private CmsMeetingDetailVo buildMeetingDetail(Long meetingId, Long currentUserId)
    {
        CmsMeetingSession session = meetingMapper.selectMeetingSessionById(meetingId);
        if (session == null)
        {
            throw new RuntimeException("会议不存在");
        }
        CmsMeetingDetailVo detail = new CmsMeetingDetailVo();
        detail.setSession(session);
        detail.setParticipants(meetingMapper.selectMeetingParticipantListByMeetingId(meetingId));
        detail.setTranscripts(meetingMapper.selectMeetingTranscriptListByMeetingId(meetingId));
        detail.setSummaries(meetingMapper.selectMeetingSummaryListByMeetingId(meetingId));
        detail.setCurrentUserId(currentUserId);
        return detail;
    }

    // ======================== AI 总结生成 ========================

    /**
     * 确保最终纪要存在
     * 没有转写时生成占位纪要，有转写时调用 AI 生成完整纪要。
     */
    private CmsMeetingSummary ensureFinalSummary(CmsMeetingSession session, String currentUserName)
    {
        CmsMeetingSummary existed = meetingMapper.selectFinalMeetingSummaryByMeetingId(session.getId());
        if (existed != null)
        {
            return existed;
        }
        List<CmsMeetingTranscript> transcripts = meetingMapper.selectMeetingTranscriptListByMeetingId(session.getId());
        if (transcripts == null || transcripts.isEmpty())
        {
            CmsMeetingSummary emptySummary = new CmsMeetingSummary();
            emptySummary.setMeetingId(session.getId());
            emptySummary.setSummaryType(SUMMARY_FINAL);
            emptySummary.setSummaryIndex(1);
            emptySummary.setSummaryText("本次会议暂无有效语音转写内容。");
            emptySummary.setSourceTranscriptCount(0);
            emptySummary.setCreateBy(currentUserName);
            emptySummary.setCreateTime(new Date());
            meetingMapper.insertMeetingSummary(emptySummary);
            session.setFinalSummary(emptySummary.getSummaryText());
            session.setUpdateBy(currentUserName);
            session.setUpdateTime(new Date());
            meetingMapper.updateMeetingSession(session);
            return emptySummary;
        }
        String summaryText;
        try
        {
            summaryText = summarizeMeeting(session, transcripts, true);
        }
        catch (IOException ex)
        {
            throw new RuntimeException("生成最终纪要失败: " + ex.getMessage(), ex);
        }
        CmsMeetingSummary summary = new CmsMeetingSummary();
        summary.setMeetingId(session.getId());
        summary.setSummaryType(SUMMARY_FINAL);
        summary.setSummaryIndex(1);
        summary.setSummaryText(summaryText);
        summary.setSourceTranscriptCount(transcripts.size());
        summary.setCreateBy(currentUserName);
        summary.setCreateTime(new Date());
        meetingMapper.insertMeetingSummary(summary);
        session.setFinalSummary(summaryText);
        session.setUpdateBy(currentUserName);
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
        return summary;
    }

    /**
     * 尝试生成阶段总结
     * 受 `stageSummaryIntervalMinutes` 配置的频率限制，只对新产生的转写做增量总结。
     */
    private void tryCreateStageSummary(CmsMeetingSession session, String currentUserName)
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
            // 只对新增的转写做阶段总结
            List<CmsMeetingTranscript> incrementTranscripts = transcripts.subList(startIndex, transcripts.size());
            String summaryText = summarizeMeeting(session, incrementTranscripts, false);
            CmsMeetingSummary summary = new CmsMeetingSummary();
            summary.setMeetingId(session.getId());
            summary.setSummaryType(SUMMARY_STAGE);
            summary.setSummaryIndex(lastStageSummary == null || lastStageSummary.getSummaryIndex() == null ? 1 : lastStageSummary.getSummaryIndex() + 1);
            summary.setSummaryText(summaryText);
            summary.setSourceTranscriptCount(transcripts.size());
            summary.setCreateBy(currentUserName);
            summary.setCreateTime(new Date());
            meetingMapper.insertMeetingSummary(summary);

            session.setLastStageSummaryAt(new Date());
            session.setUpdateBy(currentUserName);
            session.setUpdateTime(new Date());
            meetingMapper.updateMeetingSession(session);
            pushMeetingStageSummary(summary);
        }
        catch (Exception ex)
        {
            log.warn("阶段总结生成失败 meetingId={}", session.getId(), ex);
            markSessionError(session.getId(), ex.getMessage(), currentUserName);
        }
    }

    /**
     * 尝试推送实时总结
     * 基于全部转写内容生成一份滚动更新的会议总结并推送前端。
     */
    private void tryPushLiveSummary(CmsMeetingSession session)
    {
        try
        {
            List<CmsMeetingTranscript> transcripts = meetingMapper.selectMeetingTranscriptListByMeetingId(session.getId());
            if (transcripts == null || transcripts.isEmpty())
            {
                return;
            }
            String summaryText = summarizeLiveMeeting(session, transcripts);
            String normalizedSummary = StringUtils.trim(summaryText);
            if (StringUtils.isEmpty(normalizedSummary))
            {
                return;
            }
            pushMeetingLiveSummary(session.getId(), normalizedSummary, transcripts.size(), new Date());
        }
        catch (Exception ex)
        {
            log.warn("实时总结推送失败 meetingId={}", session.getId(), ex);
        }
    }

    /** 推送实时总结到前端 */
    private void pushMeetingLiveSummary(Long meetingId, String summaryText, int sourceTranscriptCount, Date updatedAt)
    {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("meetingId", meetingId);
        data.put("summaryText", summaryText);
        data.put("sourceTranscriptCount", sourceTranscriptCount);
        data.put("updatedAt", updatedAt);
        sendMeetingEvent(meetingId, "meeting_live_summary", "AI实时总结", data);
    }

    // ======================== 钉钉通知 ========================

    /** 向配置的钉钉群发送最终会议纪要 */
    private void sendFinalSummaryToDingTalk(CmsMeetingDetailVo detail)
    {
        if (detail == null || detail.getSession() == null || StringUtils.isEmpty(meetingProperties.getDingTalkWebhook()))
        {
            return;
        }
        try
        {
            String webhook = buildSignedDingTalkWebhook();
            String content = buildDingTalkMarkdown(detail);
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("msgtype", "markdown");
            Map<String, Object> markdown = new LinkedHashMap<String, Object>();
            markdown.put("title", "会议纪要 - " + detail.getSession().getTitle());
            markdown.put("text", content);
            payload.put("markdown", markdown);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            restTemplate.postForEntity(webhook, new HttpEntity<String>(objectMapper.writeValueAsString(payload), headers), String.class);
        }
        catch (Exception ex)
        {
            log.warn("发送钉钉纪要失败 meetingId={}", detail.getSession().getId(), ex);
            markSessionError(detail.getSession().getId(), ex.getMessage(), detail.getSession().getUpdateBy());
        }
    }

    /** 构建带签名校验的钉钉 Webhook URL */
    private String buildSignedDingTalkWebhook() throws Exception
    {
        if (StringUtils.isEmpty(meetingProperties.getDingTalkSecret()))
        {
            return meetingProperties.getDingTalkWebhook();
        }
        long timestamp = System.currentTimeMillis();
        String signContent = timestamp + "\n" + meetingProperties.getDingTalkSecret();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(meetingProperties.getDingTalkSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sign = Base64.getEncoder().encodeToString(mac.doFinal(signContent.getBytes(StandardCharsets.UTF_8)));
        return meetingProperties.getDingTalkWebhook()
                + "&timestamp=" + timestamp
                + "&sign=" + URLEncoder.encode(sign, "UTF-8");
    }

    /** 构建钉钉 Markdown 格式的会议纪要正文 */
    private String buildDingTalkMarkdown(CmsMeetingDetailVo detail)
    {
        CmsMeetingSession session = detail.getSession();
        StringBuilder builder = new StringBuilder();
        builder.append("### 会议纪要：").append(session.getTitle()).append("\n\n");
        builder.append("- 主持人：").append(resolveHostDisplayName(session)).append("\n");
        builder.append("- 开始时间：").append(formatDate(session.getStartedAt())).append("\n");
        builder.append("- 结束时间：").append(formatDate(session.getEndedAt())).append("\n\n");
        builder.append("#### 最终纪要\n\n");
        builder.append(StringUtils.isEmpty(session.getFinalSummary()) ? "暂无最终纪要" : session.getFinalSummary()).append("\n\n");
        if (detail.getSummaries() != null)
        {
            for (CmsMeetingSummary summary : detail.getSummaries())
            {
                if (SUMMARY_STAGE.equals(summary.getSummaryType()))
                {
                    builder.append("#### 阶段总结 ").append(summary.getSummaryIndex()).append("\n\n");
                    builder.append(summary.getSummaryText()).append("\n\n");
                }
            }
        }
        return builder.toString();
    }

    // ======================== 小米 AI 调用 ========================

    /**
     * 调用小米 ASR 接口进行音频转写
     * @param file 音频文件
     * @return 转写文本
     */
    private String transcribeAudio(MultipartFile file) throws IOException
    {
        if (StringUtils.isEmpty(meetingProperties.getXiaomiApiKey()))
        {
            throw new RuntimeException("未配置小米 ASR API Key");
        }
        String contentType = StringUtils.isEmpty(file.getContentType()) ? "audio/wav" : file.getContentType();
        String base64Audio = Base64.getEncoder().encodeToString(file.getBytes());
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("model", meetingProperties.getXiaomiAsrModel());

        List<Object> contents = new ArrayList<Object>();
        Map<String, Object> audioBlock = new LinkedHashMap<String, Object>();
        audioBlock.put("type", "input_audio");
        Map<String, Object> inputAudio = new LinkedHashMap<String, Object>();
        inputAudio.put("data", "data:" + contentType + ";base64," + base64Audio);
        audioBlock.put("input_audio", inputAudio);
        contents.add(audioBlock);

        Map<String, Object> message = new LinkedHashMap<String, Object>();
        message.put("role", "user");
        message.put("content", contents);
        root.put("messages", Collections.singletonList(message));
        Map<String, Object> asrOptions = new LinkedHashMap<String, Object>();
        asrOptions.put("language", "zh");
        root.put("asr_options", asrOptions);
        return executeXiaomiChat(root);
    }

    /**
     * 调用小米 AI 生成会议总结
     * @param isFinal true=最终纪要，false=阶段总结
     */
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

        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("model", meetingProperties.getXiaomiSummaryModel());
        List<Map<String, Object>> messages = new ArrayList<Map<String, Object>>();

        Map<String, Object> systemMessage = new LinkedHashMap<String, Object>();
        systemMessage.put("role", "system");
        systemMessage.put("content", prompt);
        messages.add(systemMessage);

        Map<String, Object> userMessage = new LinkedHashMap<String, Object>();
        userMessage.put("role", "user");
        userMessage.put("content", "会议标题：" + session.getTitle() + "\n主持人：" + resolveHostDisplayName(session) + "\n转写内容：\n" + transcriptBuilder);
        messages.add(userMessage);
        root.put("messages", messages);
        return executeXiaomiChat(root);
    }

    /**
     * 调用小米 AI 生成实时滚动总结
     * 提示词侧重连贯叙事，不做分段编号。
     */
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

        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("model", meetingProperties.getXiaomiSummaryModel());
        List<Map<String, Object>> messages = new ArrayList<Map<String, Object>>();

        Map<String, Object> systemMessage = new LinkedHashMap<String, Object>();
        systemMessage.put("role", "system");
        systemMessage.put("content",
                "你是会议实时总结助手。请根据持续更新的会议内容输出一段连贯中文总结。允许对听到的内容做同义改写，但不要改变原意；需要把举手、表情、文字互动也视为会议上下文的一部分。");
        messages.add(systemMessage);

        Map<String, Object> userMessage = new LinkedHashMap<String, Object>();
        userMessage.put("role", "user");
        userMessage.put("content", "会议标题：" + session.getTitle() + "\n主持人：" + resolveHostDisplayName(session) + "\n会议内容：\n" + transcriptBuilder);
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
        HttpEntity<String> entity = new HttpEntity<String>(objectMapper.writeValueAsString(requestBody), headers);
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

    /** 从文件名或内容类型推断音频格式 */
    private String detectAudioFormat(String fileName, String contentType)
    {
        if (StringUtils.isNotEmpty(fileName) && fileName.contains("."))
        {
            return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        }
        if (StringUtils.isNotEmpty(contentType) && contentType.contains("/"))
        {
            return contentType.substring(contentType.indexOf('/') + 1).toLowerCase(Locale.ROOT);
        }
        return "wav";
    }

    /** 解析音频发言人：指定了 userId 则查找对应参会人，否则回退到操作者 */
    private CmsMeetingParticipant resolveSpeakerParticipant(Long meetingId, Long speakerUserId, CmsMeetingParticipant operatorParticipant)
    {
        if (speakerUserId == null)
        {
            return operatorParticipant;
        }
        CmsMeetingParticipant speakerParticipant = meetingMapper.selectMeetingParticipantByMeetingIdAndUserId(meetingId, speakerUserId);
        return speakerParticipant == null ? operatorParticipant : speakerParticipant;
    }

    /** 解析显示名：优先 nickName，其次 userName */
    private String resolveDisplayName(CmsMeetingParticipant participant, String speakerDisplayName, String currentUserName)
    {
        if (participant != null)
        {
            return StringUtils.isNotEmpty(participant.getNickName()) ? participant.getNickName() : participant.getUserName();
        }
        if (StringUtils.isNotEmpty(speakerDisplayName))
        {
            return speakerDisplayName;
        }
        return currentUserName;
    }

    /**
     * 记录会议异常信息（截断至500字符）
     * @param meetingId 会议ID
     * @param errorMessage 错误信息
     * @param updateBy 操作人
     */
    private void markSessionError(Long meetingId, String errorMessage, String updateBy)
    {
        if (meetingId == null || StringUtils.isEmpty(errorMessage))
        {
            return;
        }
        CmsMeetingSession session = new CmsMeetingSession();
        session.setId(meetingId);
        session.setLastError(errorMessage.length() > 500 ? errorMessage.substring(0, 500) : errorMessage);
        session.setUpdateBy(StringUtils.isEmpty(updateBy) ? "system" : updateBy);
        session.setUpdateTime(new Date());
        meetingMapper.updateMeetingSession(session);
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

    // ======================== 数据组装辅助 ========================

    /** 构建互动 VO */
    private CmsMeetingInteractionVo buildMeetingInteraction(Long meetingId, Long userId, String displayName,
                                                            String interactionType, String content,
                                                            String transcriptText, Date createdAt)
    {
        CmsMeetingInteractionVo interaction = new CmsMeetingInteractionVo();
        interaction.setMeetingId(meetingId);
        interaction.setUserId(userId);
        interaction.setDisplayName(displayName);
        interaction.setInteractionType(interactionType);
        interaction.setContent(content);
        interaction.setTranscriptText(transcriptText);
        interaction.setCreatedAt(createdAt);
        return interaction;
    }

    /** 根据互动类型生成转写文本 */
    private String buildInteractionTranscriptText(String interactionType, String content)
    {
        if (INTERACTION_HAND.equals(interactionType))
        {
            return "举手发言。";
        }
        if (INTERACTION_EMOJI.equals(interactionType))
        {
            return "发送表情：" + content;
        }
        return "发送文字消息：" + content;
    }

    /** 解析参会人显示名：nickName > userName > currentUserName */
    private String resolveParticipantDisplayName(CmsMeetingParticipant participant, String currentUserName)
    {
        if (participant == null)
        {
            return currentUserName;
        }
        if (StringUtils.isNotEmpty(participant.getNickName()))
        {
            return participant.getNickName();
        }
        if (StringUtils.isNotEmpty(participant.getUserName()))
        {
            return participant.getUserName();
        }
        return currentUserName;
    }

    /** 解析主持人显示名：nickName > userName */
    private String resolveHostDisplayName(CmsMeetingSession session)
    {
        return StringUtils.isNotEmpty(session.getHostNickName()) ? session.getHostNickName() : session.getHostUserName();
    }

    /** 毫秒时间戳转 Date */
    private Date toDate(Long milliseconds)
    {
        return milliseconds == null ? null : new Date(milliseconds);
    }

    /** Date 转格式化字符串 */
    private String formatDate(Date date)
    {
        if (date == null)
        {
            return "-";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
    }
}
