package com.shiwu.mall.admin.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.shiwu.mall.admin.entity.AdminUser;
import com.shiwu.mall.admin.mapper.AdminUserMapper;
import com.shiwu.mall.admin.security.AdminPrincipal;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.SessionPrincipal;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 校验管理员凭证与实时账号版本
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AdminAccountService implements RealmAccountService {

    private final AdminUserMapper adminUserMapper;

    private final AdminPermissionService adminPermissionService;

    private final PasswordEncoder passwordEncoder;

    private String dummyPasswordHash;

    /**
     * 初始化不存在账号时使用的等价校验摘要
     */
    @PostConstruct
    private void initializeDummyPasswordHash() {
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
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
        AdminUser user = adminUserMapper.selectOne(new QueryWrapper<AdminUser>().eq("username", CredentialRules.normalize(username)));
        boolean hasPassword = user != null && user.getPasswordHash() != null && !user.getPasswordHash().isBlank();
        boolean valid = passwordEncoder.matches(CredentialRules.passwordValid(password) ? password : "invalid-password",
                hasPassword ? user.getPasswordHash() : dummyPasswordHash);
        List<String> roles = user == null ? List.of() : adminPermissionService.roles(user.getId());
        if (!CredentialRules.passwordValid(password) || user == null || !hasPassword || !valid
                || !Integer.valueOf(1).equals(user.getStatus()) || user.getAuthVersion() == null || roles.isEmpty()) {
            log.warn("[登录处理]凭证校验失败, realm={}, reason={}, requestId={}", realm(),
                    user == null ? "account_missing" : !valid ? "password_mismatch"
                            : roles.isEmpty() ? "no_enabled_role" : "account_unavailable",
                    MDC.get("requestId"));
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
        principal.setPermissionCodes(adminPermissionService.permissions(user.getId()));
        return principal;
    }

    /**
     * 每次访问读取账号状态及权限版本
     */
    @Override
    public boolean isCurrent(SessionPrincipal principal) {
        AdminUser user = adminUserMapper.selectById(principal.getId());
        return user != null && Integer.valueOf(1).equals(user.getStatus())
                && Objects.equals(user.getAuthVersion(), principal.getAuthVersion())
                && !adminPermissionService.roles(user.getId()).isEmpty();
    }
}
