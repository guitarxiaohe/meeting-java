package com.xiaohe.system.service.impl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.xiaohe.system.domain.SysUserSettings;
import com.xiaohe.system.mapper.SysUserSettingsMapper;
import com.xiaohe.system.service.ISysUserSettingsService;

/**
 * 用户个性化设置 服务层实现
 *
 * @author xiaohe
 */
@Service
public class SysUserSettingsServiceImpl implements ISysUserSettingsService
{
    @Autowired
    private SysUserSettingsMapper userSettingsMapper;

    /**
     * 获取用户全部设置
     *
     * @param userId 用户ID
     * @return 设置键值对
     */
    @Override
    public Map<String, String> getSettingsByUserId(Long userId)
    {
        List<SysUserSettings> list = userSettingsMapper.selectByUserId(userId);
        Map<String, String> map = new LinkedHashMap<>();
        for (SysUserSettings item : list)
        {
            map.put(item.getSettingKey(), item.getSettingValue());
        }
        return map;
    }

    /**
     * 批量保存用户设置
     *
     * @param userId 用户ID
     * @param settings 设置键值对
     * @param username 操作用户名
     */
    @Override
    public void saveSettings(Long userId, Map<String, String> settings, String username)
    {
        for (Map.Entry<String, String> entry : settings.entrySet())
        {
            SysUserSettings entity = new SysUserSettings();
            entity.setUserId(userId);
            entity.setSettingKey(entry.getKey());
            entity.setSettingValue(entry.getValue());
            entity.setCreateBy(username);
            entity.setUpdateBy(username);
            userSettingsMapper.insertOrUpdate(entity);
        }
    }
}
