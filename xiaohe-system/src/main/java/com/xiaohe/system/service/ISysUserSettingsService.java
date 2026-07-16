package com.xiaohe.system.service;

import java.util.Map;

/**
 * 用户个性化设置 服务层
 *
 * @author xiaohe
 */
public interface ISysUserSettingsService
{
    /**
     * 获取用户全部设置
     *
     * @param userId 用户ID
     * @return 设置键值对
     */
    public Map<String, String> getSettingsByUserId(Long userId);

    /**
     * 批量保存用户设置
     *
     * @param userId 用户ID
     * @param settings 设置键值对
     * @param username 操作用户名
     */
    public void saveSettings(Long userId, Map<String, String> settings, String username);
}
