package com.shiwu.mall.admin.auth;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.shiwu.mall.common.security.CredentialRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 从外部配置事务性创建初始账号且不覆盖已有账号
 */
@Slf4j
@Component
public class AdminBootstrap implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    private final TransactionTemplate transaction;

    private final PasswordEncoder encoder;

    private final String username;

    private final String password;

    private final boolean demoEnabled;

    private final String demoPassword;

    private final org.springframework.core.env.Environment environment;

    /**
     * 读取外部注入的初始化凭证
     */
    public AdminBootstrap(JdbcTemplate jdbc, TransactionTemplate transaction, PasswordEncoder encoder,
            @Value("${app.auth.bootstrap.username:}") String username,
            @Value("${app.auth.bootstrap.password:}") String password,
            @Value("${app.auth.demo.enabled:false}") boolean demoEnabled,
            @Value("${app.auth.demo.password:}") String demoPassword,
            org.springframework.core.env.Environment environment) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.demoEnabled = demoEnabled;
        this.demoPassword = demoPassword;
        this.environment = environment;
    }

    /**
     * 复用超管角色互斥锁防止多实例重复初始化
     */
    @Override
    public void run(ApplicationArguments arguments) {
        transaction.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT id FROM admin_role WHERE code='SUPER_ADMIN' FOR UPDATE", Long.class);
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM admin_user", Long.class);
            if (count != null && count == 0 && !username.isBlank()) {
                create(username, password, "初始超级管理员", "SUPER_ADMIN");
            }
            if (demoEnabled) {
                if (!environment.acceptsProfiles(org.springframework.core.env.Profiles.of("local", "dev", "test"))) {
                    throw new IllegalStateException("演示账号初始化仅允许本地和测试环境启用");
                }
                create("operator", demoPassword, "运营演示账号", "OPERATOR");
                create("admin", demoPassword, "管理演示账号", "ADMIN");
                create("super_admin", demoPassword, "超管演示账号", "SUPER_ADMIN");
            }
        });
    }

    /**
     * 仅创建不存在的账号并绑定指定内置角色
     */
    private void create(String username, String password, String displayName, String role) {
        String normalized = CredentialRules.normalize(username);
        if (!CredentialRules.usernameValid(normalized) || !CredentialRules.passwordValid(password)) {
            throw new IllegalStateException("初始账号或密码不符合安全要求");
        }
        Long existing = jdbc.queryForObject("SELECT COUNT(*) FROM admin_user WHERE username=?", Long.class, normalized);
        if (existing != null && existing > 0) {
            return;
        }
        long id = IdWorker.getId();
        jdbc.update("INSERT INTO admin_user(id,username,password_hash,display_name,status,auth_version) VALUES(?,?,?,?,1,0)",
                id, normalized, encoder.encode(password), displayName);
        Long roleId = jdbc.queryForObject("SELECT id FROM admin_role WHERE code=?", Long.class, role);
        jdbc.update("INSERT INTO admin_user_role(id,user_id,role_id) VALUES(?,?,?)", IdWorker.getId(), id, roleId);
        log.info("[登录处理]初始管理账号创建成功, accountId={}, role={}", id, role);
    }
}
