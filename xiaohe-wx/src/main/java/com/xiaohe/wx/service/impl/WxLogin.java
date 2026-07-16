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
import com.xiaohe.wx.domain.vo.WxLoginVo;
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
    private static final String QR_PREFIX = "wx:qr:";
    private static final String LOGIN_PREFIX = "wx:login:";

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

    @Override
    public String wxLogin(String code) {
        return wxUtils.code2session(code).getString("openid");
    }

    @Override
    public QrCode getQr() {
        String uuid = UUID.randomUUID().toString().replace("-", "");
        redisCache.setCacheObject(QR_PREFIX + uuid, "1", 3, TimeUnit.MINUTES);
        QrCode qrCode = new QrCode();
        qrCode.setUuid(uuid);
        qrCode.setExpireSeconds(180000);
        return qrCode;
    }

    @Override
    public QrStatus getQrStatus(String uuid) {
        QrStatus qrStatus = new QrStatus();
        String value = redisCache.getCacheObject(QR_PREFIX + uuid);
        if (value == null) {
            qrStatus.setStatus(QrStatus.Status.EXPIRED);
        } else if ("1".equals(value)) {
            qrStatus.setStatus(QrStatus.Status.PENDING);
        } else {
            qrStatus.setStatus(QrStatus.Status.CONFIRMED);
            qrStatus.setToken(value);
            // 解析 token 获取用户信息
            LoginUser loginUser = tokenService.getLoginUserByToken(value);
            if (loginUser != null) {
                SysUser user = loginUser.getUser();
                user.setNeedUpdatePassword(userService.isInitPasswordNeedModify(user));
                qrStatus.setUser(user);
                qrStatus.setRoles(permissionService.getRolePermission(user));
                qrStatus.setPermissions(permissionService.getMenuPermission(user));
                // 清楚 uuid
                redisCache.deleteObject(QR_PREFIX + uuid);
            }
        }
        return qrStatus;
    }

    @Override
    public JSONObject scanLogin(String uuid, String code) {
        JSONObject result = new JSONObject();

        JSONObject session = wxUtils.code2session(code);
        String openid = session.getString("openid");
        String sessionKey = session.getString("session_key");
        // 存 session_key 供后续注册使用
        JSONObject loginInfo = new JSONObject();
        loginInfo.put("openid", openid);
        loginInfo.put("session_key", sessionKey);
        redisCache.setCacheObject(LOGIN_PREFIX + uuid, loginInfo.toJSONString(), 10, TimeUnit.MINUTES);

        // 查是否已注册
        SysUser existUser = userService.selectUserByOpenId(openid);

        if (existUser != null) {
            LoginUser loginUser = (LoginUser) userDetailsService.createLoginUser(existUser);

            String token = tokenService.createToken(loginUser);
            // 标记二维码已登录
            redisCache.setCacheObject(QR_PREFIX +uuid, token, 5, TimeUnit.MINUTES);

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
        String sessionKey = loginInfo.getString("session_key");

        // 获取手机号
        String phone = wxUtils.getPhoneNumber(wxLoginVo.getPhoneCode());

        // 生成唯一用户名
        String username = generateUsername(wxLoginVo.getNickName());

        // 解析注册角色
        SysRole registerRole = roleMapper.checkRoleKeyUnique("common");
        if (registerRole == null || registerRole.getRoleId() == null) {
            registerRole = roleMapper.checkRoleNameUnique("普通角色");
        }

        // 创建用户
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

        // 生成 token
        LoginUser loginUser = (LoginUser) userDetailsService.createLoginUser(user);
        String token = tokenService.createToken(loginUser);

        // 标记二维码已登录
        redisCache.setCacheObject(QR_PREFIX + wxLoginVo.getUuid(), token, 5, TimeUnit.MINUTES);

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
