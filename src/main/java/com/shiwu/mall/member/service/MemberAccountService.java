package com.shiwu.mall.member.service;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.RegisterRequest;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberUserMapper;
import com.shiwu.mall.member.security.MemberPrincipal;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 实现会员注册及固定身份域认证
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MemberAccountService implements RealmAccountService {

    private final MemberUserMapper memberUserMapper;

    private final PasswordEncoder passwordEncoder;

    private final MemberNumberGenerator memberNumberGenerator;

    private String dummyPasswordHash;

    /**
     * 初始化不存在账号时使用的等价校验摘要
     */
    @PostConstruct
    private void initializeDummyPasswordHash() {
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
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
        MemberUser user = memberUserMapper.selectOne(new QueryWrapper<MemberUser>().eq("username", CredentialRules.normalize(username)));
        boolean hasPassword = user != null && user.getPasswordHash() != null && !user.getPasswordHash().isBlank();
        boolean valid = passwordEncoder.matches(CredentialRules.passwordValid(password) ? password : "invalid-password",
                hasPassword ? user.getPasswordHash() : dummyPasswordHash);
        if (!CredentialRules.passwordValid(password) || user == null || !hasPassword || !valid
                || !Integer.valueOf(1).equals(user.getStatus()) || user.getAuthVersion() == null) {
            log.warn("[登录处理]凭证校验失败, realm={}, reason={}, requestId={}", realm(),
                    user == null ? "account_missing" : !valid ? "password_mismatch" : "account_unavailable",
                    MDC.get("requestId"));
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
        MemberUser user = memberUserMapper.selectById(principal.getId());
        return user != null && Integer.valueOf(1).equals(user.getStatus())
                && Objects.equals(user.getAuthVersion(), principal.getAuthVersion());
    }

    /**
     * 使用数据库唯一约束处理并发注册
     */
    @Transactional
    public void register(RegisterRequest request) {
        if (request == null || !MemberContactService.valid(request.getEmail(), request.getPhone(), request.getGender(), request.getBirthday())) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        MemberUser user = new MemberUser();
        user.setEmail(request.getEmail().trim().toLowerCase(Locale.ROOT));
        user.setPhone(request.getPhone().trim());
        user.setGender(request.getGender());
        user.setBirthday(request.getBirthday());
        user.setEmailNotificationEnabled(!Boolean.FALSE.equals(request.getEmailNotificationEnabled()));
        user.setContactVersion(0);
        user.setId(IdGenerator.nextId());
        user.setUsername(CredentialRules.normalize(request.getUsername()));
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname() == null || request.getNickname().isBlank()
                ? user.getUsername() : request.getNickname().trim());
        user.setStatus(1);
        user.setAuthVersion(0L);
        user.setProfileVersion(0);
        user.setCreateBy(user.getId().toString());
        user.setUpdateBy(user.getId().toString());
        for (int attempt = 0; attempt < 5; attempt++) {
            user.setMemberNo(memberNumberGenerator.nextNumber());
            try {
                memberUserMapper.insert(user);
                return;
            } catch (DuplicateKeyException exception) {
                if (memberUserMapper.selectCount(new QueryWrapper<MemberUser>().eq("username", user.getUsername())) > 0) {
                    throw new BusinessException(MemberErrorCode.USERNAME_EXISTS);
                }
                if (memberUserMapper.selectCount(new QueryWrapper<MemberUser>().eq("member_no", user.getMemberNo())) == 0) {
                    throw exception;
                }
            }
        }
        throw new BusinessException(MemberErrorCode.MEMBER_NO_CONFLICT);
    }
}
