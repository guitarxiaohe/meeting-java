package com.xiaohe.framework.web.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import com.xiaohe.common.constant.UserConstants;
import com.xiaohe.common.core.domain.entity.SysRole;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.core.domain.model.RegisterBody;
import com.xiaohe.system.mapper.SysRoleMapper;
import com.xiaohe.system.service.ISysConfigService;
import com.xiaohe.system.service.ISysUserService;

@ExtendWith(MockitoExtension.class)
class SysRegisterServiceTest
{
    @Mock
    private ISysUserService userService;

    @Mock
    private ISysConfigService configService;

    @Mock
    private SysRoleMapper roleMapper;

    @InjectMocks
    private SysRegisterService registerService;

    @Test
    void shouldBindCommonRoleBeforePersistRegisterUser()
    {
        RegisterBody registerBody = new RegisterBody();
        registerBody.setUsername("new_user");
        registerBody.setPassword("secret123");

        SysRole commonRole = new SysRole();
        commonRole.setRoleId(2L);

        when(configService.selectRegisterOnOff()).thenReturn(true);
        when(configService.selectCaptchaOnOff()).thenReturn(false);
        when(userService.checkUserNameUnique("new_user")).thenReturn(UserConstants.UNIQUE);
        when(roleMapper.checkRoleKeyUnique("common")).thenReturn(commonRole);
        when(userService.registerUser(any(SysUser.class))).thenReturn(false);

        String msg = registerService.register(registerBody);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).registerUser(captor.capture());
        SysUser savedUser = captor.getValue();
        assertEquals("注册失败,请联系系统管理人员", msg);
        assertEquals("new_user", savedUser.getUserName());
        assertArrayEquals(new Long[] { 2L }, savedUser.getRoleIds());
    }

    @Test
    void shouldFallbackToRoleNameWhenRoleKeyMissing()
    {
        RegisterBody registerBody = new RegisterBody();
        registerBody.setUsername("fallback_user");
        registerBody.setPassword("secret123");

        SysRole commonRole = new SysRole();
        commonRole.setRoleId(3L);
        commonRole.setRoleName("普通角色");

        when(configService.selectRegisterOnOff()).thenReturn(true);
        when(configService.selectCaptchaOnOff()).thenReturn(false);
        when(userService.checkUserNameUnique("fallback_user")).thenReturn(UserConstants.UNIQUE);
        when(roleMapper.checkRoleKeyUnique("common")).thenReturn(null);
        when(roleMapper.checkRoleNameUnique("普通角色")).thenReturn(commonRole);
        when(userService.registerUser(any(SysUser.class))).thenReturn(false);

        registerService.register(registerBody);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).registerUser(captor.capture());
        SysUser savedUser = captor.getValue();
        assertArrayEquals(new Long[] { 3L }, savedUser.getRoleIds());
    }

    @Test
    void shouldRejectRegisterWhenRegisterClosed()
    {
        RegisterBody registerBody = new RegisterBody();
        registerBody.setUsername("closed_user");
        registerBody.setPassword("secret123");

        when(configService.selectRegisterOnOff()).thenReturn(false);

        String msg = registerService.register(registerBody);

        assertEquals("当前系统没有开启注册功能！", msg);
    }
}
