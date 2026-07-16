package com.xiaohe.web.controller.system;

import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.xiaohe.common.core.controller.BaseController;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.system.service.ISysUserSettingsService;

/**
 * 用户个性化设置 控制器
 *
 * @author xiaohe
 */
@RestController
@RequestMapping("/system/userSettings")
public class SysUserSettingsController extends BaseController
{
    @Autowired
    private ISysUserSettingsService userSettingsService;

    /**
     * 获取当前用户全部设置
     */
    @GetMapping
    public AjaxResult getSettings()
    {
        Map<String, String> settings = userSettingsService.getSettingsByUserId(getUserId());
        return AjaxResult.success(settings);
    }

    /**
     * 批量保存当前用户设置
     */
    @PutMapping
    public AjaxResult saveSettings(@RequestBody Map<String, String> settings)
    {
        userSettingsService.saveSettings(getUserId(), settings, getUsername());
        return AjaxResult.success();
    }
}
