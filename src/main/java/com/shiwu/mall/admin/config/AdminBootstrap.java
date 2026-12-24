package com.shiwu.mall.admin.config;

import com.shiwu.mall.admin.mapper.AdminDataMapper;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.util.IdGenerator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 从外部配置事务性创建初始账号且不覆盖已有账号
 */
@Slf4j
@Component
public class AdminBootstrap implements ApplicationRunner {

    private final AdminDataMapper adminDataMapper;

    private final TransactionTemplate transactionTemplate;

    private final PasswordEncoder passwordEncoder;

    private final String username;

    private final String password;

    private final boolean demoEnabled;

    private final String demoPassword;

    private final Environment environment;

    /**
     * 读取外部注入的初始化凭证
     */
    public AdminBootstrap(AdminDataMapper adminDataMapper, TransactionTemplate transactionTemplate, PasswordEncoder passwordEncoder,
            @Value("${app.auth.bootstrap.username:}") String username,
            @Value("${app.auth.bootstrap.password:}") String password,
            @Value("${app.auth.demo.enabled:false}") boolean demoEnabled,
            @Value("${app.auth.demo.password:}") String demoPassword,
            Environment environment) {
        this.adminDataMapper = adminDataMapper;
        this.transactionTemplate = transactionTemplate;
        this.passwordEncoder = passwordEncoder;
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
        transactionTemplate.executeWithoutResult(status -> {
            adminDataMapper.selectSuperAdminRoleIdForUpdate();
            long count = adminDataMapper.countAdmins();
            if (count == 0 && !username.isBlank()) {
                create(username, password, "初始超级管理员", "SUPER_ADMIN");
            }
            if (demoEnabled) {
                if (!environment.acceptsProfiles(Profiles.of("local", "dev", "test"))) {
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
        if (adminDataMapper.countAdminByUsername(normalized) > 0) {
            return;
        }
        Long id = IdGenerator.nextId();
        adminDataMapper.insertAdmin(id, normalized, passwordEncoder.encode(password), displayName, "SYSTEM");
        Long roleId = adminDataMapper.selectRoleIdForUpdate(role);
        adminDataMapper.insertUserRole(IdGenerator.nextId(), id, roleId, "SYSTEM");
        log.info("[登录处理]初始管理账号创建成功, accountId={}, role={}", id, role);
    }
}
