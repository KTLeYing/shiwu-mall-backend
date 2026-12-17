package com.shiwu.mall.member.auth;

import java.time.Instant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.security.dto.RegisterRequest;
import com.shiwu.mall.member.account.MemberUser;
import com.shiwu.mall.member.account.MemberUserMapper;
import com.shiwu.mall.member.exception.MemberErrorCode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 实现会员注册及固定身份域认证
 */
@Service
@lombok.extern.slf4j.Slf4j
public class MemberAccountService implements RealmAccountService {

    private final MemberUserMapper mapper;

    private final PasswordEncoder encoder;

    private final String dummyHash;

    /**
     * 初始化数据库入口及等价校验摘要
     */
    public MemberAccountService(MemberUserMapper mapper, PasswordEncoder encoder) {
        this.mapper = mapper;
        this.encoder = encoder;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    /**
     * 返回固定会员身份域
     */
    @Override
    public String realm() {
        return "H5";
    }

    /**
     * 校验会员密码与状态
     */
    @Override
    public SessionPrincipal authenticate(String username, String password) {
        MemberUser user = mapper.selectOne(new QueryWrapper<MemberUser>().eq("username", CredentialRules.normalize(username)));
        boolean valid = encoder.matches(CredentialRules.passwordValid(password) ? password : "invalid-password",
                user == null ? dummyHash : user.getPasswordHash());
        if (!CredentialRules.passwordValid(password) || user == null || !valid || user.getStatus() != 1) {
            log.warn("[登录处理]凭证校验失败, realm={}, reason={}, requestId={}", realm(),
                    user == null ? "account_missing" : !valid ? "password_mismatch" : "account_unavailable",
                    org.slf4j.MDC.get("requestId"));
            throw new BadCredentialsException("invalid_credentials");
        }
        MemberPrincipal principal = new MemberPrincipal();
        principal.setId(user.getId().toString());
        principal.setRealm(realm());
        principal.setUsername(user.getUsername());
        principal.setDisplayName(user.getNickname());
        principal.setAuthVersion(user.getAuthVersion());
        principal.setLoginAt(Instant.now());
        return principal;
    }

    /**
     * 每次请求检查状态与认证版本
     */
    @Override
    public boolean isCurrent(SessionPrincipal principal) {
        MemberUser user = mapper.selectById(principal.getId());
        return user != null && user.getStatus() == 1 && user.getAuthVersion() == principal.getAuthVersion();
    }

    /**
     * 使用数据库唯一约束处理并发注册
     */
    @Transactional
    public void register(RegisterRequest request) {
        MemberUser user = new MemberUser();
        user.setId(IdWorker.getId());
        user.setUsername(CredentialRules.normalize(request.getUsername()));
        user.setPasswordHash(encoder.encode(request.getPassword()));
        user.setNickname(request.getNickname() == null || request.getNickname().isBlank()
                ? user.getUsername() : request.getNickname().trim());
        user.setStatus(1);
        user.setAuthVersion(0L);
        try {
            mapper.insert(user);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(MemberErrorCode.USERNAME_EXISTS);
        }
    }
}
