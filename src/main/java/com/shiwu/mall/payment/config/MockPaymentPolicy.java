package com.shiwu.mall.payment.config;

import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 默认关闭模拟支付，并禁止生产配置通过显式开关绕过环境限制
 */
@Component
@RequiredArgsConstructor
public class MockPaymentPolicy {

    private final Environment environment;

    /**
     * 生产 profile 始终优先拒绝，开发或测试 profile 仍需显式打开开关
     */
    public boolean enabled() {
        var profiles = Arrays.asList(environment.getActiveProfiles());
        return !profiles.contains("prod") && !profiles.contains("production")
                && (profiles.contains("dev") || profiles.contains("test"))
                && environment.getProperty("app.payment.mock-enabled", Boolean.class, false);
    }
}
