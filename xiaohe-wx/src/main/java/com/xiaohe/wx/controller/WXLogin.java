package com.xiaohe.wx.controller;

import com.alibaba.fastjson.JSONObject;
import com.xiaohe.common.config.XiaoHeConfig;
import com.xiaohe.common.core.domain.AjaxResult;
import com.xiaohe.common.utils.file.FileUploadUtils;
import com.xiaohe.wx.domain.QrCode;
import com.xiaohe.wx.domain.QrStatus;
import com.xiaohe.wx.domain.vo.WxLoginVo;
import com.xiaohe.wx.service.IWxLogin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static com.xiaohe.wx.domain.QrStatus.Status.EXPIRED;

@RestController
@RequestMapping("wx")
public class WXLogin {

    @Autowired
    private IWxLogin wxLoginService;

    @PostMapping("/auth/login")
    public AjaxResult wxLogin(@RequestParam String code) {
        return AjaxResult.success(wxLoginService.wxLogin(code));
    }

    @GetMapping("/auth/get-qr")
    public AjaxResult getQr() {
        return AjaxResult.success(wxLoginService.getQr());
    }

    @GetMapping("/auth/get-qr/status")
    public AjaxResult getQrStatus(@RequestParam String uuid) {
        return AjaxResult.success(wxLoginService.getQrStatus(uuid));
    }

    /**
     * 扫码后给 uuid 的那条信息状态改为已扫码
     * @param uuid
     * @return
     */
    @PostMapping("/auth/set-status")
    public AjaxResult setQrStatus(@RequestParam String uuid) {
        return AjaxResult.success(wxLoginService.setQrStatus(uuid));
    }
    @PostMapping("/auth/scan-login")
    public AjaxResult scanLogin(@RequestBody Map<String, String> body) {
        String uuid = body.get("uuid");
        String code = body.get("code");
        QrStatus qrStatus =  wxLoginService.getQrStatus(uuid);
        if (qrStatus.getStatus() == QrStatus.Status.EXPIRED ) {
            return AjaxResult.error("二维码过期");
        }
        JSONObject result = wxLoginService.scanLogin(uuid, code);
        return AjaxResult.success(result);
    }

    @PostMapping("/auth/register")
    public AjaxResult register(@RequestBody WxLoginVo wxLoginVo)  {
//        String avatarPath = FileUploadUtils.upload(XiaoHeConfig.getAvatarPath(), wxLoginVo.getAvatar());
        JSONObject result = wxLoginService.register(wxLoginVo);
        return AjaxResult.success(result);
    }
}
