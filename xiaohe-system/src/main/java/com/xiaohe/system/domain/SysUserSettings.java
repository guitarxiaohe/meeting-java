package com.xiaohe.system.domain;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.xiaohe.common.core.domain.BaseEntity;

/**
 * 用户个性化设置表 sys_user_settings
 *
 * @author xiaohe
 */
public class SysUserSettings extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键 */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 设置键 */
    private String settingKey;

    /** 设置值 */
    private String settingValue;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public String getSettingKey()
    {
        return settingKey;
    }

    public void setSettingKey(String settingKey)
    {
        this.settingKey = settingKey;
    }

    public String getSettingValue()
    {
        return settingValue;
    }

    public void setSettingValue(String settingValue)
    {
        this.settingValue = settingValue;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this, ToStringStyle.MULTI_LINE_STYLE)
            .append("id", getId())
            .append("userId", getUserId())
            .append("settingKey", getSettingKey())
            .append("settingValue", getSettingValue())
            .append("createBy", getCreateBy())
            .append("createTime", getCreateTime())
            .append("updateBy", getUpdateBy())
            .append("updateTime", getUpdateTime())
            .toString();
    }
}
