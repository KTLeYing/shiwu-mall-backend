package com.shiwu.mall.common.security;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 定义两端会话安全配置
 */
@Data
@ConfigurationProperties("app.auth")
public class AuthProperties {

    private boolean secureCookie;

    private String sessionPrefix = "shiwu:session";

    private String loginPrefix = "shiwu:login";

    private Duration adminIdle = Duration.ofMinutes(30);

    private Duration adminAbsolute = Duration.ofHours(8);

    private Duration h5Idle = Duration.ofHours(24);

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
