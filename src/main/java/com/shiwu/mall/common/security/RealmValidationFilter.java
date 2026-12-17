package com.shiwu.mall.common.security;

import java.io.IOException;
import java.time.Instant;

import com.shiwu.mall.common.config.AuthProperties;
import com.shiwu.mall.common.exception.CommonErrorCode;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 在每次请求校验身份域和账号实时版本
 */
@Slf4j
@RequiredArgsConstructor
public class RealmValidationFilter extends OncePerRequestFilter {

    private final RealmAccountService realmAccountService;

    private final AuthProperties authProperties;

    private final SecurityResponseWriter securityResponseWriter;

    /**
     * 拒绝身份域错误或已经撤销的会话
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            Object value = authentication.getPrincipal();
            String reason = invalidReason(value);
            if (reason != null) {
                String accountId = value instanceof SessionPrincipal principal ? principal.getId() : "unknown";
                SecurityContextHolder.clearContext();
                if (request.getSession(false) != null) {
                    request.getSession(false).invalidate();
                }
                log.info("[会话处理]登录状态失效, realm={}, accountId={}, reason={}, requestId={}", realmAccountService.realm(),
                        accountId, reason, RequestIdFilter.getRequestId(request));
                securityResponseWriter.write(request, response, 401, CommonErrorCode.UNAUTHORIZED);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * 返回不含凭证或会话标识的失效原因
     */
    private String invalidReason(Object value) {
        if (!(value instanceof SessionPrincipal principal)) {
            return "invalid_principal";
        }
        if (!realmAccountService.realm().equals(principal.getRealm())) {
            return "realm_mismatch";
        }
        if (principal.getLoginAt() == null) {
            return "missing_login_time";
        }
        if (!Instant.now().isBefore(principal.getLoginAt().plus(authProperties.absolute(realmAccountService.realm())))) {
            return "absolute_expired";
        }
        return realmAccountService.isCurrent(principal) ? null : "account_or_authorization_changed";
    }
}
