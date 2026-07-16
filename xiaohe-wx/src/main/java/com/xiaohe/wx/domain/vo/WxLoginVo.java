package com.xiaohe.wx.domain.vo;

import lombok.Data;

/**
 * 微信登录 Vo
 */
@Data
public class WxLoginVo {
    /**
     * 账号
     */
    private  String userName;
    /**
     * 微信唯一码
     */
    private  String openId;
    /**
     * 密码
     */
    private  String password ;
    private String uuid;
    private String nickName;
    private String phoneCode;
    private  String avatarUrl;



}
