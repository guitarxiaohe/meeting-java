package com.xiaohe.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 读取项目相关配置
 * 
 * @author xiaohe
 */
@Component
@ConfigurationProperties(prefix = "xiaohe")
public class XiaoHeConfig
{
    /** 项目名称 */
    private String name;

    /** 版本 */
    private String version;

    /** 版权年份 */
    private String copyrightYear;

    /** 实例演示开关 */
    private boolean demoEnabled;

    /** 上传路径 */
    private static String profile;

    private static String baseUrl;

    private static String defaultPassword;

    /** 获取地址开关 */
    private static boolean addressEnabled;

    /** 验证码类型 */
    private static String captchaType;

    public String getName()
    {
        return name;
    }


    public void setName(String name)
    {
        this.name = name;
    }

    public String getVersion()
    {
        return version;
    }

    public void setVersion(String version)
    {
        this.version = version;
    }

    public String getCopyrightYear()
    {
        return copyrightYear;
    }

    public void setCopyrightYear(String copyrightYear)
    {
        this.copyrightYear = copyrightYear;
    }

    public boolean isDemoEnabled()
    {
        return demoEnabled;
    }

    public void setDemoEnabled(boolean demoEnabled)
    {
        this.demoEnabled = demoEnabled;
    }

    public static String getProfile()
    {
        return profile;
    }


    public static String getBaseUrl()
    {
        return baseUrl;
    }

    public void setProfile(String profile)
    {
        XiaoHeConfig.profile = profile;
    }


    public void setBaseUrl(String baseUrl)
    {
        XiaoHeConfig.baseUrl = baseUrl;
    }
    public void setDefaultPassword(String defaultPassword)
    {
        XiaoHeConfig.defaultPassword = defaultPassword;
    }

    public static boolean isAddressEnabled()
    {
        return addressEnabled;
    }

    public void setAddressEnabled(boolean addressEnabled)
    {
        XiaoHeConfig.addressEnabled = addressEnabled;
    }

    public static String getCaptchaType() {
        return captchaType;
    }

    public void setCaptchaType(String captchaType) {
        XiaoHeConfig.captchaType = captchaType;
    }


    /**
     * 获取导入上传路径
     */
    public static String getImportPath()
    {
        return getProfile() + "/import";
    }

    /**
     * 获取头像上传路径
     */
    public static String getAvatarPath()
    {
        return getProfile() + "/upload";
    }

    /**
     * 获取下载路径
     */
    public static String getDownloadPath()
    {
        return getProfile() + "/download/";
    }

    /**
     * 获取上传路径
     */
    public static String getUploadPath()
    {
        return getProfile() + "/upload";
    }

    public static String getBaseUrlPath()
    {
        return getBaseUrl() ;
    }


    /**
     * 项目默认密码
     * @return
     */
    public static  String getDefaultPassWord(){
        return XiaoHeConfig.defaultPassword;}
}
