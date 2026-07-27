package com.xiaohe.wx.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.xiaohe.common.core.domain.entity.SysRole;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.core.domain.model.LoginUser;
import com.xiaohe.common.core.redis.RedisCache;
import com.xiaohe.common.utils.SecurityUtils;
import com.xiaohe.framework.web.service.SysPermissionService;
import com.xiaohe.framework.web.service.TokenService;
import com.xiaohe.framework.web.service.UserDetailsServiceImpl;
import com.xiaohe.system.mapper.SysRoleMapper;
import com.xiaohe.system.service.ISysUserService;
import com.xiaohe.wx.domain.QrCode;
import com.xiaohe.wx.domain.QrStatus;
import com.xiaohe.wx.domain.UuidWx;
import com.xiaohe.wx.domain.vo.WxLoginVo;
import com.xiaohe.wx.mapper.UuidWxMapper;
import com.xiaohe.wx.service.IWxLogin;
import com.xiaohe.wx.utils.WxUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class WxLogin implements IWxLogin {

    private static final Logger log = LoggerFactory.getLogger(WxLogin.class);
    private static final String LOGIN_PREFIX = "wx:login:";
    /** 二维码有效期（分钟） */
    private static final int QR_EXPIRE_MINUTES = 3;

    @Autowired
    private WxUtils wxUtils;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private UserDetailsServiceImpl userDetailsService;

    @Autowired
    private SysRoleMapper roleMapper;

    @Autowired
    private SysPermissionService permissionService;

    @Autowired
    private UuidWxMapper uuidWxMapper;

    @Override
    public String wxLogin(String code) {
        return wxUtils.code2session(code).getString("openid");
    }

    @Override
    public QrCode getQr() {
        String uuid = UUID.randomUUID().toString().replace("-", "");
//        String uuid = "c9b952ca981e466ea0ccf729a8629ba6";
        UuidWx uuidWx = new UuidWx();
        uuidWx.setUuid(uuid);
        uuidWx.setStatus("PENDING");
        uuidWx.setGenerationTime(new Date());
        uuidWx.setEndTime(new Date(System.currentTimeMillis() + QR_EXPIRE_MINUTES * 60 * 1000L));
        uuidWxMapper.insert(uuidWx);

        QrCode qrCode = new QrCode();
        qrCode.setUuid(uuid);
        qrCode.setExpireSeconds(QR_EXPIRE_MINUTES * 60);
        return qrCode;
    }

    @Override
    public QrStatus getQrStatus(String uuid) {
        QrStatus qrStatus = new QrStatus();
        UuidWx uuidWx = uuidWxMapper.selectByUuid(uuid);
        if (uuidWx == null) {
            qrStatus.setStatus(QrStatus.Status.EXPIRED);
            return qrStatus;
        }
        // 检查是否过期
        if (uuidWx.getEndTime() != null && uuidWx.getEndTime().before(new Date())) {
            qrStatus.setStatus(QrStatus.Status.EXPIRED);
            return qrStatus;
        }
        String status = uuidWx.getStatus();
        if ("PENDING".equals(status)) {
            qrStatus.setStatus(QrStatus.Status.PENDING);
        } else if ("SCANNING".equals(status)) {
            qrStatus.setStatus(QrStatus.Status.SCANNING);
        } else if ("CONFIRMED".equals(status)) {
            qrStatus.setStatus(QrStatus.Status.CONFIRMED);
            // 从 token 获取用户信息
            String token = redisCache.getCacheObject("wx:qr:" + uuid);
            if (token != null) {
                qrStatus.setToken(token);
                LoginUser loginUser = tokenService.getLoginUserByToken(token);
                if (loginUser != null) {
                    SysUser user = loginUser.getUser();
                    user.setNeedUpdatePassword(userService.isInitPasswordNeedModify(user));
                    qrStatus.setUser(user);
                    qrStatus.setRoles(permissionService.getRolePermission(user));
                    qrStatus.setPermissions(permissionService.getMenuPermission(user));
                }
            }
        } else {
            qrStatus.setStatus(QrStatus.Status.EXPIRED);
        }
        return qrStatus;
    }

    /**
     *  前台扫码后改变当前 uuid 状态为扫码确认中
     * @param uuid
     * @return
     */
    @Override
    public QrStatus setQrStatus(String uuid) {
        UuidWx uuidWxs = uuidWxMapper.selectByUuid(uuid);
        if (uuidWxs == null) {
            throw new RuntimeException("二维码不存在");
        }
        uuidWxs.setStatus("SCANNING");
        uuidWxs.setSanTime(new Date());
        uuidWxMapper.update(uuidWxs);
        return getQrStatus(uuid);
    }

    @Override
    public JSONObject scanLogin(String uuid, String code) {
        JSONObject result = new JSONObject();

        JSONObject session = wxUtils.code2session(code);
        String openid = session.getString("openid");
        String sessionKey = session.getString("session_key");

        JSONObject loginInfo = new JSONObject();
        loginInfo.put("openid", openid);
        loginInfo.put("session_key", sessionKey);
        redisCache.setCacheObject(LOGIN_PREFIX + uuid, loginInfo.toJSONString(), 10, TimeUnit.MINUTES);

        // 更新扫码时间
        UuidWx uuidWx = uuidWxMapper.selectByUuid(uuid);
        if (uuidWx != null) {
            uuidWx.setSanTime(new Date());
            uuidWxMapper.update(uuidWx);
        }

        SysUser existUser = userService.selectUserByOpenId(openid);
        if (existUser != null) {
            LoginUser loginUser = (LoginUser) userDetailsService.createLoginUser(existUser);
            String token = tokenService.createToken(loginUser);
            redisCache.setCacheObject("wx:qr:" + uuid, token, 5, TimeUnit.MINUTES);
            // 更新状态为已确认
            if (uuidWx != null) {
                uuidWx.setStatus("CONFIRMED");
                uuidWxMapper.update(uuidWx);
            }
            result.put("token", token);
        } else {
            result.put("needRegister", true);
        }
        return result;
    }

    @Override
    public JSONObject register(WxLoginVo wxLoginVo) {
        String loginJson = redisCache.getCacheObject(LOGIN_PREFIX + wxLoginVo.getUuid());
        if (loginJson == null) {
            throw new RuntimeException("扫码登录信息已过期，请重新扫码");
        }
        JSONObject loginInfo = JSONObject.parseObject(loginJson);
        String openid = loginInfo.getString("openid");

        String phone = wxUtils.getPhoneNumber(wxLoginVo.getPhoneCode());
        String username = generateUsername(wxLoginVo.getNickName());

        SysRole registerRole = roleMapper.checkRoleKeyUnique("common");
        if (registerRole == null || registerRole.getRoleId() == null) {
            registerRole = roleMapper.checkRoleNameUnique("普通角色");
        }

        SysUser user = new SysUser();
        user.setUserName(phone);
        user.setNickName(wxLoginVo.getNickName());
        user.setPhonenumber(phone);
        user.setAvatar(wxLoginVo.getAvatarUrl());
        user.setPassword(SecurityUtils.encryptPassword(UUID.randomUUID().toString()));
        user.setUserType("01");
        user.setStatus("0");
        user.setPwdUpdateDate(new Date());
        user.setOpenId(openid);
        if (registerRole != null) {
            user.setRoleIds(new Long[]{registerRole.getRoleId()});
        }
        userService.registerUser(user);

        LoginUser loginUser = (LoginUser) userDetailsService.createLoginUser(user);
        String token = tokenService.createToken(loginUser);

        // 更新 DB 状态 + Redis 缓存
        UuidWx uuidWx = uuidWxMapper.selectByUuid(wxLoginVo.getUuid());
        if (uuidWx != null) {
            uuidWx.setStatus("CONFIRMED");
            uuidWxMapper.update(uuidWx);
        }
        redisCache.setCacheObject("wx:qr:" + wxLoginVo.getUuid(), token, 5, TimeUnit.MINUTES);

        JSONObject result = new JSONObject();
        result.put("token", token);
        return result;
    }

    private String generateUsername(String nickName) {
        String base = "wx" + nickName.replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fa5]", "");
        if (base.length() > 18) {
            base = base.substring(0, 18);
        }
        String username = base;
        String uniqueCheck = userService.checkUserNameUnique(username);
        int suffix = 1;
        while (uniqueCheck != null && suffix < 100) {
            username = base + suffix;
            uniqueCheck = userService.checkUserNameUnique(username);
            suffix++;
        }
        return username;
    }
}
