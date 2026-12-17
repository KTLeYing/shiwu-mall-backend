package com.shiwu.mall.common.security;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.security.dto.CsrfResponse;
import com.shiwu.mall.common.security.dto.LoginRequest;
import com.shiwu.mall.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Service;

/**
 * 统一执行显式会话轮换和安全上下文持久化
 */
@Slf4j
@Service
public class LoginFlow {

    private final Map<String, ProviderManager> managers;

    private final LoginRateLimiter limiter;

    private final SecurityResponseWriter writer;

    private final HttpSessionCsrfTokenRepository csrf;

    private final HttpSessionSecurityContextRepository contexts;

    /**
     * 为每个固定身份域建立独立认证管理器
     */
    public LoginFlow(List<RealmAccountService> services, LoginRateLimiter limiter, SecurityResponseWriter writer,
            HttpSessionCsrfTokenRepository csrf, HttpSessionSecurityContextRepository contexts) {
        this.managers = services.stream().collect(Collectors.toMap(RealmAccountService::realm,
                service -> new ProviderManager(new RealmAuthenticationProvider(service))));
        this.limiter = limiter;
        this.writer = writer;
        this.csrf = csrf;
        this.contexts = contexts;
    }

    /**
     * 获取当前端会话令牌并强制实际创建匿名会话
     */
    public CsrfResponse csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        CsrfResponse response = new CsrfResponse();
        response.setHeaderName(token.getHeaderName());
        response.setParameterName(token.getParameterName());
        response.setToken(token.getToken());
        return response;
    }

    /**
     * 校验频率与凭证并保存已轮换的身份
     */
    public SessionPrincipal login(String realm, LoginRequest input, HttpServletRequest request,
            HttpServletResponse response, ErrorCode failure, ErrorCode tooFrequent) throws IOException {
        String ip = request.getRemoteAddr();
        if (!limiter.allow(realm, input.getUsername(), ip)) {
            writer.write(request, response, 429, tooFrequent);
            return null;
        }
        Authentication authentication;
        try {
            authentication = managers.get(realm).authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    CredentialRules.normalize(input.getUsername()), input.getPassword()));
        } catch (BadCredentialsException exception) {
            limiter.failed(realm, input.getUsername(), ip);
            log.warn("[登录处理]登录失败, realm={}, reason={}, requestId={}", realm, "invalid_credentials",
                    RequestIdFilter.getRequestId(request));
            writer.write(request, response, 200, failure);
            return null;
        }
        limiter.succeeded(realm, input.getUsername(), ip);
        new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrf))).onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        SessionPrincipal principal = (SessionPrincipal) authentication.getPrincipal();
        log.info("[登录处理]登录成功, realm={}, accountId={}, requestId={}", realm, principal.getId(),
                RequestIdFilter.getRequestId(request));
        return principal;
    }

    /**
     * 只清理当前端当前会话和旧 CSRF
     */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        csrf.saveToken(null, request, response);
        SecurityContextHolder.clearContext();
        if (request.getSession(false) != null) {
            request.getSession(false).invalidate();
        }
    }
}
