package com.xiaohe.wx.utils;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.xiaohe.common.core.redis.RedisCache;
import com.xiaohe.wx.config.WxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class WxUtils {

    private static final Logger log = LoggerFactory.getLogger(WxUtils.class);
    private static final String CACHE_KEY = "wx:access_token";

    @Autowired
    private WxProperties wxProperties;

    @Autowired
    private RedisCache redisCache;

    /**
     * 小程序登录：用 js_code 换取 session_key 和 openid
     */
    public JSONObject code2session(String code) {
        String url = "https://api.weixin.qq.com/sns/jscode2session?grant_type=authorization_code&appid="
                + wxProperties.getAppId() + "&secret=" + wxProperties.getAppSecret() + "&js_code=" + code;
        JSONObject result = JSON.parseObject(WxHttpUtils.doGet(url));
        if (result.getInteger("errcode") != null && result.getInteger("errcode") != 0) {
            log.error("微信 code2session 失败: {}", result.toJSONString());
            throw new RuntimeException("微信 code2session 失败: " + result.getString("errmsg"));
        }
        return result;
    }

    /**
     * 获取微信手机号（通过 getPhoneNumber 返回的 code 换取）
     */
    public String getPhoneNumber(String code) {
        String accessToken = getAccessToken();
        String url = "https://api.weixin.qq.com/wxa/business/getuserphonenumber?access_token=" + accessToken;
        JSONObject body = new JSONObject();
        body.put("code", code);
        JSONObject result = JSON.parseObject(WxHttpUtils.doPost(url, body.toJSONString()));
        if (result.getInteger("errcode") != null && result.getInteger("errcode") != 0) {
            log.error("获取微信手机号失败: {}", result.toJSONString());
            throw new RuntimeException("获取微信手机号失败: " + result.getString("errmsg"));
        }
        return result.getJSONObject("phone_info").getString("phoneNumber");
    }

    /**
     * 获取微信 access_token，优先从 Redis 缓存读取，过期自动刷新
     */
    public String getAccessToken() {
        String cached = redisCache.getCacheObject(CACHE_KEY);
        if (cached != null) {
            return cached;
            
        }
        String url = "https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid="
                + wxProperties.getAppId() + "&secret=" + wxProperties.getAppSecret();
        JSONObject result = JSON.parseObject(WxHttpUtils.doGet(url));
        String accessToken = result.getString("access_token");
        if (accessToken == null) {
            log.error("获取微信 access_token 失败: {}", result.toJSONString());
            throw new RuntimeException("获取微信 access_token 失败");
        }
        Integer expiresIn = result.getInteger("expires_in");
        if (expiresIn == null) {
            expiresIn = 7200;
        }
        // 提前 60 秒过期，留缓冲
        int ttl = Math.max(expiresIn - 60, 1);
        redisCache.setCacheObject(CACHE_KEY, accessToken, ttl, TimeUnit.SECONDS);
        log.info("微信 access_token 已刷新，有效期 {} 秒", ttl);
        return accessToken;
    }
}
