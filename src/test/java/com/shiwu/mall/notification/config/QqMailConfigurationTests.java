package com.shiwu.mall.notification.config;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 从正式配置验证QQ统一发件的安全连接及凭据边界，不连接外部SMTP
 */
class QqMailConfigurationTests {

    /**
     * 配置使用SSL且发件地址默认取已配置账号
     */
    @Test
    void qqProfileUsesSslAndTheConfiguredAccount() throws IOException {
        MockEnvironment environment = environment();
        assertThat(environment.getProperty("spring.mail.host")).isEqualTo("smtp.qq.com");
        assertThat(environment.getProperty("spring.mail.port", Integer.class)).isEqualTo(465);
        assertThat(environment.getProperty("spring.mail.properties.mail.smtp.ssl.enable", Boolean.class)).isTrue();
        assertThat(environment.getProperty("spring.mail.properties.mail.smtp.ssl.checkserveridentity", Boolean.class)).isTrue();
        assertThat(environment.getProperty("app.notification.from")).isEqualTo("sender@qq.com");
        assertThatCode(() -> new QqMailConfiguration(environment).validateConfiguration()).doesNotThrowAnyException();
    }

    /**
     * 缺少账号或授权码时拒绝启用且错误不包含凭据
     */
    @Test
    void missingCredentialsAreRejectedWithoutDisclosingValues() throws IOException {
        MockEnvironment missingAccount = environment().withProperty("spring.mail.username", "");
        assertThatThrownBy(() -> new QqMailConfiguration(missingAccount).validateConfiguration())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("QQ发件邮箱账号");
        MockEnvironment missingPassword = environment().withProperty("spring.mail.password", " ");
        assertThatThrownBy(() -> new QqMailConfiguration(missingPassword).validateConfiguration())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SMTP授权码")
                .hasMessageNotContaining("sender@qq.com");
    }

    /**
     * 发件人必须匹配认证账号，旧本地SMTP参数与不安全连接不能混用
     */
    @Test
    void rejectsWrongSenderAndIncompatibleTransportOverrides() throws IOException {
        MockEnvironment wrongSender = environment().withProperty("app.notification.from", "other@qq.com");
        assertThatThrownBy(() -> new QqMailConfiguration(wrongSender).validateConfiguration())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("发件地址必须与SMTP账号一致");
        List<Map.Entry<String, String>> invalidSettings = List.of(
                Map.entry("spring.mail.host", "127.0.0.1"),
                Map.entry("spring.mail.port", "1025"),
                Map.entry("spring.mail.properties.mail.smtp.auth", "false"),
                Map.entry("spring.mail.properties.mail.smtp.ssl.enable", "false"),
                Map.entry("spring.mail.properties.mail.smtp.ssl.checkserveridentity", "false"),
                Map.entry("spring.mail.properties.mail.smtp.starttls.enable", "true"));
        for (var setting : invalidSettings) {
            MockEnvironment invalid = environment().withProperty(setting.getKey(), setting.getValue());
            assertThatThrownBy(() -> new QqMailConfiguration(invalid).validateConfiguration())
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("465端口与SSL");
        }
    }

    /**
     * 显式关闭工作器时不要求准备实际发送凭据
     */
    @Test
    void disabledWorkerCanStartWithoutCredentials() throws IOException {
        MockEnvironment environment = environment().withProperty("spring.mail.username", "")
                .withProperty("spring.mail.password", "").withProperty("app.notification.worker-enabled", "false");
        assertThatCode(() -> new QqMailConfiguration(environment).validateConfiguration()).doesNotThrowAnyException();
    }

    /**
     * 本地测试收件箱等其他运行方式不加载QQ专用检查
     */
    @Test
    void qqConfigurationOnlyLoadsWhenItsProfileIsSelected() throws IOException {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.setEnvironment(environment());
            context.register(QqMailConfiguration.class);
            context.refresh();
            assertThat(context.getBeansOfType(QqMailConfiguration.class)).isEmpty();
        }
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            MockEnvironment environment = environment();
            environment.setActiveProfiles("qq-mail");
            context.setEnvironment(environment);
            context.register(QqMailConfiguration.class);
            context.refresh();
            assertThat(context.getBeansOfType(QqMailConfiguration.class)).hasSize(1);
        }
    }

    /**
     * QQ模式缺少授权码时在上下文启动期失败，不启动邮件发送
     */
    @Test
    void qqContextCannotStartWithMissingAuthorizationCode() throws IOException {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            MockEnvironment environment = environment().withProperty("spring.mail.password", "");
            environment.setActiveProfiles("qq-mail");
            context.setEnvironment(environment);
            context.register(QqMailConfiguration.class);
            assertThatThrownBy(context::refresh)
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("QQ邮件配置不完整，请在本地配置SMTP授权码，不能使用QQ登录密码");
        }
    }

    /**
     * 使用仅测试用凭据加载正式YAML，不读取个人本地配置
     */
    private MockEnvironment environment() throws IOException {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.mail.username", "sender@qq.com")
                .withProperty("spring.mail.password", "test-only-authorization-code");
        for (PropertySource<?> source : new YamlPropertySourceLoader().load("qq-mail", new ClassPathResource("application-qq-mail.yml"))) {
            environment.getPropertySources().addLast(source);
        }
        return environment;
    }
}
