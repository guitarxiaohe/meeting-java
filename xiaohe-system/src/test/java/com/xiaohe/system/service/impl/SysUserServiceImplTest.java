package com.xiaohe.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.xiaohe.common.core.domain.entity.SysUser;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.system.service.ISysConfigService;

@ExtendWith(MockitoExtension.class)
class SysUserServiceImplTest
{
    @Mock
    private ISysConfigService configService;

    @InjectMocks
    private SysUserServiceImpl userService;

    @Test
    void shouldRequirePasswordChangeWhenStrategyEnabledAndPasswordNeverUpdated()
    {
        SysUser user = new SysUser();

        when(configService.selectConfigByKey("sys.account.initPasswordModify")).thenReturn("1");

        assertTrue(userService.isInitPasswordNeedModify(user));
    }

    @Test
    void shouldNotRequirePasswordChangeWhenPasswordAlreadyUpdated()
    {
        SysUser user = new SysUser();
        user.setPwdUpdateDate(new Date());

        when(configService.selectConfigByKey("sys.account.initPasswordModify")).thenReturn("1");

        assertFalse(userService.isInitPasswordNeedModify(user));
    }

    @Test
    void shouldRejectPasswordWithoutLetterAndDigit()
    {
        assertThrows(ServiceException.class, () -> userService.checkPasswordPolicy("123456"));
    }

    @Test
    void shouldAcceptPasswordWithLetterAndDigitBetweenSixAndTwelveChars()
    {
        assertDoesNotThrow(() -> userService.checkPasswordPolicy("abc123"));
    }
}
