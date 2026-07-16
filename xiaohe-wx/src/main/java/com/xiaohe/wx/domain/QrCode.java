package com.xiaohe.wx.domain;

import lombok.Data;

@Data
public class QrCode {
    private String uuid;
    private  Number expireSeconds ;
}
