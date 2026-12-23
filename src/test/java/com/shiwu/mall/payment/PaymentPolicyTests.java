package com.shiwu.mall.payment;

import com.shiwu.mall.payment.config.MockPaymentPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 模拟支付默认关闭且生产 profile 不允许被开关绕过
 */
class PaymentPolicyTests {

    /**
     * 仅开发测试 profile 配合显式开关可用
     */
    @Test
    void requiresExplicitFlagAndNonProductionDevelopmentProfile() {
        MockEnvironment environment = new MockEnvironment();
        MockPaymentPolicy policy = new MockPaymentPolicy(environment);
        assertThat(policy.enabled()).isFalse();
        environment.setActiveProfiles("test");
        assertThat(policy.enabled()).isFalse();
        environment.setProperty("app.payment.mock-enabled", "true");
        assertThat(policy.enabled()).isTrue();
        environment.setActiveProfiles("dev");
        assertThat(policy.enabled()).isTrue();
        environment.setActiveProfiles("test", "prod");
        assertThat(policy.enabled()).isFalse();
        environment.setActiveProfiles("dev", "production");
        assertThat(policy.enabled()).isFalse();
        environment.setActiveProfiles("staging");
        assertThat(policy.enabled()).isFalse();
    }
}
