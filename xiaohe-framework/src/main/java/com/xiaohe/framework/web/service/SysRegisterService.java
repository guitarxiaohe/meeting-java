package com.xiaohe.framework.web.service;

import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.xiaohe.common.constant.Constants;
import com.xiaohe.common.constant.UserConstants;
import com.xiaohe.common.core.domain.entity.SysRole;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.core.domain.model.RegisterBody;
import com.xiaohe.common.core.redis.RedisCache;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.common.exception.user.CaptchaException;
import com.xiaohe.common.exception.user.CaptchaExpireException;
import com.xiaohe.common.utils.MessageUtils;
import com.xiaohe.common.utils.SecurityUtils;
import com.xiaohe.common.utils.StringUtils;
import com.xiaohe.framework.manager.AsyncManager;
import com.xiaohe.framework.manager.factory.AsyncFactory;
import com.xiaohe.system.mapper.SysRoleMapper;
import com.xiaohe.system.service.ISysConfigService;
import com.xiaohe.system.service.ISysUserService;

/**
 * 注册校验方法
 * 
 * @author xiaohe
 */
@Component
public class SysRegisterService
{
    private static final String REGISTER_ROLE_KEY = "common";
    private static final String REGISTER_ROLE_NAME = "普通角色";
    private static final String REGISTER_USER_TYPE = "01";

    @Autowired
    private ISysUserService userService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private SysRoleMapper roleMapper;

    /**
     * 注册
     */
    public String register(RegisterBody registerBody)
    {
        String msg = "", username = registerBody.getUsername(), password = registerBody.getPassword();
        boolean registerOnOff = configService.selectRegisterOnOff();
        if (!registerOnOff)
        {
            return "当前系统没有开启注册功能！";
        }

        boolean captchaOnOff = configService.selectCaptchaOnOff();
        // 验证码开关
        if (captchaOnOff)
        {
            validateCaptcha(username, registerBody.getCode(), registerBody.getUuid());
        }

        if (StringUtils.isEmpty(username))
        {
            msg = "用户名不能为空";
        }
        else if (StringUtils.isEmpty(password))
        {
            msg = "用户密码不能为空";
        }
        else if (username.length() < UserConstants.USERNAME_MIN_LENGTH
                || username.length() > UserConstants.USERNAME_MAX_LENGTH)
        {
            msg = "账户长度必须在2到20个字符之间";
        }
        else if (password.length() < UserConstants.PASSWORD_MIN_LENGTH
                || password.length() > UserConstants.PASSWORD_MAX_LENGTH)
        {
            msg = MessageUtils.message("user.password.format.error");
        }
        else if (UserConstants.NOT_UNIQUE.equals(userService.checkUserNameUnique(username))||"匿名用户".equals(username))
        {
            msg = "保存用户'" + username + "'失败，注册账号已存在";
        }
        else
        {
            try
            {
                userService.checkPasswordPolicy(password);
            }
            catch (ServiceException e)
            {
                return e.getMessage();
            }
            SysRole registerRole = resolveRegisterRole();
            if (registerRole == null || registerRole.getRoleId() == null)
            {
                return "注册失败，系统未配置普通角色";
            }
            SysUser sysUser = new SysUser();
            sysUser.setUserName(username);
            sysUser.setNickName(username);
            sysUser.setUserType(REGISTER_USER_TYPE);
            sysUser.setStatus("0");
            sysUser.setRoleIds(new Long[] { registerRole.getRoleId() });
            sysUser.setPwdUpdateDate(new Date());
            sysUser.setPassword(SecurityUtils.encryptPassword(registerBody.getPassword()));
            boolean regFlag = userService.registerUser(sysUser);
            if (!regFlag)
            {
                msg = "注册失败,请联系系统管理人员";
            }
            else
            {
                AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.REGISTER,
                        MessageUtils.message("user.register.success")));
            }
        }
        return msg;
    }

    /**
     * 解析注册默认角色
     */
    private SysRole resolveRegisterRole()
    {
        SysRole registerRole = roleMapper.checkRoleKeyUnique(REGISTER_ROLE_KEY);
        if (registerRole != null && registerRole.getRoleId() != null)
        {
            return registerRole;
        }
        return roleMapper.checkRoleNameUnique(REGISTER_ROLE_NAME);
    }

    /**
     * 校验验证码
     * 
     * @param username 用户名
     * @param code 验证码
     * @param uuid 唯一标识
     * @return 结果
     */
    public void validateCaptcha(String username, String code, String uuid)
    {
        String verifyKey = Constants.CAPTCHA_CODE_KEY + uuid;
        String captcha = redisCache.getCacheObject(verifyKey);
        redisCache.deleteObject(verifyKey);
        if (captcha == null)
        {
            throw new CaptchaExpireException();
        }
        if (!code.equalsIgnoreCase(captcha))
        {
            throw new CaptchaException();
        }
    }
}
