package com.shiwu.mall.member.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.SessionRevocationService;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.common.util.RedisUtil;
import com.shiwu.mall.member.constant.RedisKeyConstant;
import com.shiwu.mall.member.dto.request.EmailCodeSendRequest;
import com.shiwu.mall.member.dto.request.EmailCodeVerifyRequest;
import com.shiwu.mall.member.dto.request.PasswordChangeRequest;
import com.shiwu.mall.member.dto.request.PasswordResetRequest;
import com.shiwu.mall.member.dto.request.PasswordResetSendRequest;
import com.shiwu.mall.member.dto.vo.SecuritySummaryVO;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberSecurityMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 多实例会员安全操作，验证码仅以摘要保存并原子消费
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MemberSecurityService {

    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberSecurityMapper memberSecurityMapper;
    private final PasswordEncoder passwordEncoder;
    private final RedisUtil redisUtil;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final PlatformTransactionManager transactionManager;
    private final SessionRevocationService sessionRevocationService;

    @Qualifier("memberSecurityMailExecutor")
    private final TaskExecutor memberSecurityMailExecutor;

    @Value("${app.member.security.environment:${spring.profiles.active:default}}")
    private String environment;

    @Value("${app.notification.from:notification@shiwu.test}")
    private String from;

    /**
     * 返回最新脱敏联系邮箱与验证状态
     */
    @Transactional(readOnly = true)
    public SecuritySummaryVO summary(String memberId) {
        MemberUser member = available(memberSecurityMapper.current(memberId));
        SecuritySummaryVO summaryVO = new SecuritySummaryVO();
        String email = normalizeEmail(member.getEmail());
        int separator = email.indexOf('@');
        summaryVO.setMaskedEmail(separator > 0 ? email.substring(0, 1) + "***" + email.substring(separator) : "");
        summaryVO.setEmailVerified(!email.isBlank() && email.equals(memberSecurityMapper.verifiedEmail(memberId)));
        summaryVO.setContactVersion(version(member));
        return summaryVO;
    }

    /**
     * 先锁定快照并写入短码摘要，提交后在事务外发送认证邮件
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sendEmail(String memberId, EmailCodeSendRequest input, String clientAddress) {
        limit("verify:" + memberId, clientAddress);
        Challenge challenge = new TransactionTemplate(transactionManager).execute(status -> {
            MemberUser member = available(memberSecurityMapper.lock(memberId));
            checkVersion(member, input.getContactVersion());
            checkPassword(member, input.getCurrentPassword());
            if (!validEmail(member.getEmail())) {
                throw new BusinessException(MemberErrorCode.EMAIL_VERIFICATION_UNAVAILABLE);
            }
            return prepare(member, "verify", memberId);
        });
        if (!deliver(challenge)) {
            throw new BusinessException(MemberErrorCode.EMAIL_VERIFICATION_UNAVAILABLE);
        }
    }

    /**
     * 联系版本和认证版本均匹配时一次性消费验证码并建立唯一邮箱绑定
     */
    @Transactional
    public void verifyEmail(String memberId, EmailCodeVerifyRequest input) {
        MemberUser member = available(memberSecurityMapper.lock(memberId));
        checkVersion(member, input.getContactVersion());
        consume(member, "verify", memberId, input.getCode());
        if (Objects.equals(member.getEmail(), memberSecurityMapper.verifiedEmail(memberId))) {
            return;
        }
        try {
            memberSecurityMapper.revoke(memberId);
            memberSecurityMapper.bind(IdGenerator.nextId(), memberId, normalizeEmail(member.getEmail()));
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(MemberErrorCode.EMAIL_VERIFICATION_UNAVAILABLE);
        }
        log.info("[会员账号安全处理]邮箱验证完成, memberId={}", memberId);
    }

    /**
     * 校验当前密码后更新摘要和认证版本，提交后清理旧会话
     */
    @Transactional
    public void changePassword(String memberId, PasswordChangeRequest input) {
        if (redisUtil.increment(key("password-check", memberId), 1, Duration.ofMinutes(15)) > 5) {
            throw new BusinessException(MemberErrorCode.SECURITY_TOO_FREQUENT);
        }
        MemberUser member = available(memberSecurityMapper.lock(memberId));
        checkPassword(member, input.getCurrentPassword());
        updatePassword(member, input.getNewPassword());
    }

    /**
     * 未知账号及邮箱不匹配统一返回，匹配的短码异步派发且不等待 SMTP
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sendReset(PasswordResetSendRequest input, String clientAddress) {
        String username = CredentialRules.normalize(input.getUsername());
        String email = normalizeEmail(input.getEmail());
        String identity = username + ":" + email;
        limit("reset:" + identity, clientAddress);
        Challenge challenge = new TransactionTemplate(transactionManager).execute(status -> {
            String memberId = memberSecurityMapper.findId(username);
            MemberUser member = memberId == null ? null : memberSecurityMapper.lock(memberId);
            if (!resetEligible(member, email)) {
                return null;
            }
            return prepare(member, "reset", identity);
        });
        if (challenge != null) {
            try {
                memberSecurityMailExecutor.execute(() -> deliver(challenge));
            } catch (TaskRejectedException exception) {
                invalidate(challenge);
                log.warn("[会员账号安全处理]认证邮件派发暂不可用");
            }
        }
    }

    /**
     * 用户名、当前已验证邮箱、用途与账号版本均匹配后方可重置密码
     */
    @Transactional
    public void resetPassword(PasswordResetRequest input) {
        if (!CredentialRules.passwordValid(input.getNewPassword())) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        String username = CredentialRules.normalize(input.getUsername());
        String email = normalizeEmail(input.getEmail());
        String memberId = memberSecurityMapper.findId(username);
        MemberUser member = memberId == null ? null : memberSecurityMapper.lock(memberId);
        if (!resetEligible(member, email)) {
            throw new BusinessException(MemberErrorCode.SECURITY_CODE_INVALID);
        }
        consume(member, "reset", username + ":" + email, input.getCode());
        updatePassword(member, input.getNewPassword());
    }

    private Challenge prepare(MemberUser member, String purpose, String identity) {
        String code = String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100_000_000));
        String key = key(purpose, identity);
        String value = digest(binding(member, purpose, code));
        redisUtil.setSingleUse(key, value, CODE_TTL);
        return new Challenge(key, value, normalizeEmail(member.getEmail()), code);
    }

    private void consume(MemberUser member, String purpose, String identity, String code) {
        String expected = digest(binding(member, purpose, code == null ? "" : code));
        if (!redisUtil.consumeSingleUse(key(purpose, identity), expected, 5)) {
            throw new BusinessException(MemberErrorCode.SECURITY_CODE_INVALID);
        }
    }

    private String binding(MemberUser member, String purpose, String code) {
        return purpose + ":" + member.getId() + ":" + member.getAuthVersion() + ":" + version(member)
                + ":" + normalizeEmail(member.getEmail()) + ":" + code;
    }

    private boolean deliver(Challenge challenge) {
        if (challenge == null) {
            return false;
        }
        try {
            if (!Objects.equals(redisUtil.get(challenge.key), challenge.value)) {
                return false;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(challenge.email);
            message.setSubject("拾物商城账号安全验证码");
            message.setText("您的账号安全验证码为：" + challenge.code + "，五分钟内有效，请勿转告他人。非本人操作请忽略。");
            mailSenderProvider.getObject().send(message);
            return true;
        } catch (RuntimeException exception) {
            invalidate(challenge);
            log.warn("[会员账号安全处理]认证邮件发送失败");
            return false;
        }
    }

    private void invalidate(Challenge challenge) {
        try {
            redisUtil.deleteIfEqual(challenge.key, challenge.value);
        } catch (RuntimeException exception) {
            log.warn("[会员账号安全处理]认证邮件挑战清理暂不可用，等待自动过期");
        }
    }

    private void limit(String identity, String clientAddress) {
        long sourceCount = redisUtil.increment(key("send-ip", clientAddress), 1, Duration.ofHours(1));
        long accountCount = redisUtil.increment(key("send-hour", identity), 1, Duration.ofHours(1));
        if (sourceCount > 30 || accountCount > 5
                || !redisUtil.setIfAbsent(key("send-cooldown", identity), "1", Duration.ofSeconds(60))) {
            throw new BusinessException(MemberErrorCode.SECURITY_TOO_FREQUENT);
        }
    }

    private String key(String purpose, String identity) {
        return RedisKeyConstant.security(environment, purpose, digest(identity));
    }

    private void updatePassword(MemberUser member, String password) {
        if (!CredentialRules.passwordValid(password)) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        if (member.getAuthVersion() == Long.MAX_VALUE || memberSecurityMapper.changePassword(member.getId().toString(),
                passwordEncoder.encode(password), member.getAuthVersion()) != 1) {
            throw new BusinessException(MemberErrorCode.SECURITY_CREDENTIAL_INVALID);
        }
        String memberId = member.getId().toString();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 认证版本已经持久化，清理失败仍由版本检查保障旧会话失效
             */
            @Override
            public void afterCommit() {
                sessionRevocationService.revoke("H5", memberId);
            }
        });
        log.info("[会员账号安全处理]密码更新完成, memberId={}", memberId);
    }

    private MemberUser available(MemberUser member) {
        if (member == null || !Integer.valueOf(1).equals(member.getStatus()) || member.getAuthVersion() == null) {
            throw new BusinessException(MemberErrorCode.SECURITY_CREDENTIAL_INVALID);
        }
        return member;
    }

    private boolean resetEligible(MemberUser member, String email) {
        return member != null && Integer.valueOf(1).equals(member.getStatus()) && member.getAuthVersion() != null
                && validEmail(email) && email.equals(normalizeEmail(member.getEmail()))
                && email.equals(memberSecurityMapper.verifiedEmail(member.getId().toString()));
    }

    private void checkPassword(MemberUser member, String password) {
        if (!CredentialRules.passwordValid(password) || member.getPasswordHash() == null
                || !passwordEncoder.matches(password, member.getPasswordHash())) {
            throw new BusinessException(MemberErrorCode.SECURITY_CREDENTIAL_INVALID);
        }
    }

    private void checkVersion(MemberUser member, Integer expected) {
        if (expected == null || expected != version(member)) {
            throw new BusinessException(MemberErrorCode.CONTACT_VERSION_CONFLICT);
        }
    }

    private int version(MemberUser member) {
        return member.getContactVersion() == null ? 0 : member.getContactVersion();
    }

    private boolean validEmail(String email) {
        return email != null && email.length() <= 256 && email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("安全摘要算法不可用", exception);
        }
    }

    /**
     * 短暂保留发送所需数据，不持久化明文短码且禁止生成对象日志
     */
    private static final class Challenge {

        private final String key;
        private final String value;
        private final String email;
        private final String code;

        /**
         * 邮件发送所需的事务外快照
         */
        private Challenge(String key, String value, String email, String code) {
            this.key = key;
            this.value = value;
            this.email = email;
            this.code = code;
        }
    }
}
