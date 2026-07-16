package com.xiaohe.framework.web.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.xiaohe.common.constant.UserConstants;
import com.xiaohe.common.core.domain.model.RegisterBody;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.system.mapper.SysRoleMapper;
import com.xiaohe.system.service.ISysConfigService;
import com.xiaohe.system.service.ISysUserService;

@ExtendWith(MockitoExtension.class)
class SysRegisterServicePasswordRuleTest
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
    void shouldRejectPasswordWithoutLetterAndDigit()
    {
        RegisterBody registerBody = new RegisterBody();
        registerBody.setUsername("new_user");
        registerBody.setPassword("123456");

        when(configService.selectRegisterOnOff()).thenReturn(true);
        when(configService.selectCaptchaOnOff()).thenReturn(false);
        doThrow(new ServiceException(UserConstants.PASSWORD_POLICY_MESSAGE))
                .when(userService).checkPasswordPolicy("123456");

        String msg = registerService.register(registerBody);

        assertEquals(UserConstants.PASSWORD_POLICY_MESSAGE, msg);
        verify(userService).checkPasswordPolicy("123456");
        verify(userService, never()).registerUser(org.mockito.ArgumentMatchers.any());
        verify(roleMapper, never()).checkRoleKeyUnique(org.mockito.ArgumentMatchers.anyString());
    }
}
