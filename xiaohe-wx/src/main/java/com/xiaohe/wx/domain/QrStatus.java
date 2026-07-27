package com.xiaohe.wx.domain;

import com.xiaohe.common.core.domain.entity.SysUser;
import lombok.Data;

import java.util.Set;

@Data
public class QrStatus {
    public enum Status {
        /** 等待扫码 */
        PENDING,
        /** 扫码确认中 */
        SCANNING,
        /** 已扫码确认 */
        CONFIRMED,
        /** 二维码已过期 */
        EXPIRED
    }

    private Status status;
    private String token;
    /** 用户信息，仅 CONFIRMED 时有值 */
    private SysUser user;
    /** 角色集合，仅 CONFIRMED 时有值 */
    private Set<String> roles;
    /** 权限集合，仅 CONFIRMED 时有值 */
    private Set<String> permissions;
}
