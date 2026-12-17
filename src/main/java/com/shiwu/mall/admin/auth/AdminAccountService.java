package com.shiwu.mall.admin.auth;

import java.time.Instant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.shiwu.mall.admin.account.AdminUser;
import com.shiwu.mall.admin.account.AdminUserMapper;
import com.shiwu.mall.admin.permission.AdminPermissionService;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.SessionPrincipal;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 校验管理员凭证与实时账号版本
 */
@Service
@lombok.extern.slf4j.Slf4j
public class AdminAccountService implements RealmAccountService {

    private final AdminUserMapper mapper;

    private final AdminPermissionService permissions;

    private final PasswordEncoder encoder;

    private final String dummyHash;

    /**
     * 初始化持久化查询和等价密码校验摘要
     */
    public AdminAccountService(AdminUserMapper mapper, AdminPermissionService permissions, PasswordEncoder encoder) {
        this.mapper = mapper;
        this.permissions = permissions;
        this.encoder = encoder;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    /**
     * 返回固定管理身份域
     */
    @Override
    public String realm() {
        return "ADMIN";
    }

    /**
     * 从数据库校验账号且只返回必要快照
     */
    @Override
    public SessionPrincipal authenticate(String username, String password) {
        AdminUser user = mapper.selectOne(new QueryWrapper<AdminUser>().eq("username", CredentialRules.normalize(username)));
        boolean valid = encoder.matches(CredentialRules.passwordValid(password) ? password : "invalid-password",
                user == null ? dummyHash : user.getPasswordHash());
        java.util.List<String> roles = user == null ? java.util.List.of() : permissions.roles(user.getId());
        if (!CredentialRules.passwordValid(password) || user == null || !valid || user.getStatus() != 1 || roles.isEmpty()) {
            log.warn("[登录处理]凭证校验失败, realm={}, reason={}, requestId={}", realm(),
                    user == null ? "account_missing" : !valid ? "password_mismatch"
                            : roles.isEmpty() ? "no_enabled_role" : "account_unavailable",
                    org.slf4j.MDC.get("requestId"));
            throw new BadCredentialsException("invalid_credentials");
        }
        AdminPrincipal principal = new AdminPrincipal();
        principal.setId(user.getId().toString());
        principal.setRealm(realm());
        principal.setUsername(user.getUsername());
        principal.setDisplayName(user.getDisplayName());
        principal.setAuthVersion(user.getAuthVersion());
        principal.setLoginAt(Instant.now());
        principal.setRoleCodes(roles);
        principal.setPermissionCodes(permissions.permissions(user.getId()));
        return principal;
    }

    /**
     * 每次访问读取账号状态及权限版本
     */
    @Override
    public boolean isCurrent(SessionPrincipal principal) {
        AdminUser user = mapper.selectById(principal.getId());
        return user != null && user.getStatus() == 1 && user.getAuthVersion() == principal.getAuthVersion()
                && !permissions.roles(user.getId()).isEmpty();
    }
}
