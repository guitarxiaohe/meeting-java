package com.xiaohe.wx.service;

import com.alibaba.fastjson.JSONObject;
import com.xiaohe.wx.domain.QrCode;
import com.xiaohe.wx.domain.QrStatus;
import com.xiaohe.wx.domain.UuidWx;
import com.xiaohe.wx.domain.vo.WxLoginVo;

public interface IWxLogin {

    String wxLogin(String code);

    QrCode getQr();

    QrStatus getQrStatus(String uuid);

    QrStatus setQrStatus(String uuid);

    JSONObject scanLogin(String uuid, String code);

    JSONObject register(WxLoginVo wxLoginVo);
}
