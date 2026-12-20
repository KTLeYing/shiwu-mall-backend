package com.shiwu.mall.common.config;

import java.time.Duration;

import com.shiwu.mall.common.constant.RedisKeyConstant;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 定义两端会话安全配置
 */
@Data
@ConfigurationProperties("app.auth")
public class AuthProperties {

    private boolean secureCookie;

    private String sessionPrefix = RedisKeyConstant.SESSION_PREFIX;

    private String loginPrefix = RedisKeyConstant.LOGIN_PREFIX;

    private Duration adminIdle = Duration.ofDays(1);

    private Duration adminAbsolute = Duration.ofDays(3);

    private Duration h5Idle = Duration.ofDays(2);

    private Duration h5Absolute = Duration.ofDays(7);

    /**
     * 读取身份域空闲期限
     */
    public Duration idle(String realm) {
        return "ADMIN".equals(realm) ? adminIdle : h5Idle;
    }

    /**
     * 读取身份域绝对期限
     */
    public Duration absolute(String realm) {
        return "ADMIN".equals(realm) ? adminAbsolute : h5Absolute;
    }
}
