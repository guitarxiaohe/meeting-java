package com.xiaohe.wx.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

public class WxHttpUtils {

    private static final Logger log = LoggerFactory.getLogger(WxHttpUtils.class);
    private static final RestTemplate restTemplate = new RestTemplate();

    /**
     * 发送 GET 请求，返回字符串
     */
    public static String doGet(String url) {
        return doGet(url, String.class);
    }

    /**
     * 发送 GET 请求，返回指定类型
     */
    public static <T> T doGet(String url, Class<T> responseType) {
        log.info("GET {}", url);
        ResponseEntity<T> response = restTemplate.getForEntity(url, responseType);
        return response.getBody();
    }

    /**
     * 发送 POST 请求 (JSON body)，返回字符串
     */
    public static String doPost(String url, String json) {
        return doPost(url, json, String.class);
    }

    /**
     * 发送 POST 请求 (JSON body)，返回指定类型
     */
    public static <T> T doPost(String url, String json, Class<T> responseType) {
        log.info("POST {} body: {}", url, json);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> entity = new HttpEntity<>(json, headers);
        ResponseEntity<T> response = restTemplate.postForEntity(url, entity, responseType);
        return response.getBody();
    }
}
