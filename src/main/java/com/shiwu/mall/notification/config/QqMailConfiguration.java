package com.shiwu.mall.notification.config;

import java.util.Locale;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * 检查统一 QQ 发件配置，不限制会员收件邮箱的服务商
 */
@Configuration(proxyBeanMethods = false)
@Profile("qq-mail")
@RequiredArgsConstructor
@Slf4j
public class QqMailConfiguration {

    private final Environment environment;

    /**
     * 启用实际发送前检查凭据与安全连接，错误提示不携带配置值
     */
    @PostConstruct
    public void validateConfiguration() {
        if (!environment.getProperty("app.notification.enabled", Boolean.class, false)
                || !environment.getProperty("app.notification.worker-enabled", Boolean.class, false)) {
            return;
        }
        String username = environment.getProperty("spring.mail.username", "").trim();
        String password = environment.getProperty("spring.mail.password", "");
        String from = environment.getProperty("app.notification.from", "").trim();
        if (!username.toLowerCase(Locale.ROOT).matches("[^\\s@]+@qq\\.com")) {
            throw new IllegalStateException("QQ邮件配置不完整，请在本地配置完整的QQ发件邮箱账号");
        }
        if (password.isBlank()) {
            throw new IllegalStateException("QQ邮件配置不完整，请在本地配置SMTP授权码，不能使用QQ登录密码");
        }
        if (!username.equalsIgnoreCase(from)) {
            throw new IllegalStateException("QQ邮件配置无效，系统发件地址必须与SMTP账号一致");
        }
        if (!"smtp.qq.com".equalsIgnoreCase(environment.getProperty("spring.mail.host", ""))
                || environment.getProperty("spring.mail.port", Integer.class, 0) != 465
                || !environment.getProperty("spring.mail.properties.mail.smtp.auth", Boolean.class, false)
                || !environment.getProperty("spring.mail.properties.mail.smtp.ssl.enable", Boolean.class, false)
                || !environment.getProperty("spring.mail.properties.mail.smtp.ssl.checkserveridentity", Boolean.class, false)
                || environment.getProperty("spring.mail.properties.mail.smtp.starttls.enable", Boolean.class, false)) {
            throw new IllegalStateException("QQ邮件配置无效，请使用smtp.qq.com的465端口与SSL，并移除旧的本地SMTP启动参数");
        }
        log.info("[邮件配置处理]QQ统一发件配置校验通过, provider={}, port={}", "QQ", 465);
    }
}
