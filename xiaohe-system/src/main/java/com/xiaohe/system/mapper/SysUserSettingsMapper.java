package com.xiaohe.system.mapper;

import java.util.List;
import com.xiaohe.system.domain.SysUserSettings;

/**
 * 用户个性化设置 数据层
 *
 * @author xiaohe
 */
public interface SysUserSettingsMapper
{
    /**
     * 查询用户全部设置
     *
     * @param userId 用户ID
     * @return 设置列表
     */
    public List<SysUserSettings> selectByUserId(Long userId);

    /**
     * 新增或更新设置（UPSERT）
     *
     * @param settings 设置信息
     * @return 结果
     */
    public int insertOrUpdate(SysUserSettings settings);

    /**
     * 删除用户全部设置
     *
     * @param userId 用户ID
     * @return 结果
     */
    public int deleteByUserId(Long userId);
}
