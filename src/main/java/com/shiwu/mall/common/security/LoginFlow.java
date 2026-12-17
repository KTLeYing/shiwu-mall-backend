package com.shiwu.mall.common.security;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.shiwu.mall.common.dto.request.LoginRequest;
import com.shiwu.mall.common.dto.vo.CsrfVO;
import com.shiwu.mall.common.exception.ErrorCode;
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

    private final Map<String, ProviderManager> authenticationManagers;

    private final LoginRateLimiter loginRateLimiter;

    private final SecurityResponseWriter securityResponseWriter;

    private final HttpSessionCsrfTokenRepository csrfTokenRepository;

    private final HttpSessionSecurityContextRepository securityContextRepository;

    /**
     * 为每个固定身份域建立独立认证管理器
     */
    public LoginFlow(List<RealmAccountService> realmAccountServices, LoginRateLimiter loginRateLimiter,
            SecurityResponseWriter securityResponseWriter,
            HttpSessionCsrfTokenRepository csrfTokenRepository, HttpSessionSecurityContextRepository securityContextRepository) {
        this.authenticationManagers = realmAccountServices.stream().collect(Collectors.toMap(RealmAccountService::realm,
                service -> new ProviderManager(new RealmAuthenticationProvider(service))));
        this.loginRateLimiter = loginRateLimiter;
        this.securityResponseWriter = securityResponseWriter;
        this.csrfTokenRepository = csrfTokenRepository;
        this.securityContextRepository = securityContextRepository;
    }

    /**
     * 获取当前端会话令牌并强制实际创建匿名会话
     */
    public CsrfVO csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        CsrfVO csrfVO = new CsrfVO();
        csrfVO.setHeaderName(token.getHeaderName());
        csrfVO.setParameterName(token.getParameterName());
        csrfVO.setToken(token.getToken());
        return csrfVO;
    }

    /**
     * 校验频率与凭证并保存已轮换的身份
     */
    public SessionPrincipal login(String realm, LoginRequest loginRequest, HttpServletRequest request,
            HttpServletResponse response, ErrorCode loginFailureErrorCode, ErrorCode loginTooFrequentErrorCode) throws IOException {
        String clientIp = request.getRemoteAddr();
        if (!loginRateLimiter.allow(realm, loginRequest.getUsername(), clientIp)) {
            securityResponseWriter.write(request, response, 429, loginTooFrequentErrorCode);
            return null;
        }
        Authentication authentication;
        try {
            authentication = authenticationManagers.get(realm).authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    CredentialRules.normalize(loginRequest.getUsername()), loginRequest.getPassword()));
        } catch (BadCredentialsException exception) {
            loginRateLimiter.failed(realm, loginRequest.getUsername(), clientIp);
            log.warn("[登录处理]登录失败, realm={}, reason={}, requestId={}", realm, "invalid_credentials",
                    RequestIdFilter.getRequestId(request));
            securityResponseWriter.write(request, response, 200, loginFailureErrorCode);
            return null;
        }
        loginRateLimiter.succeeded(realm, loginRequest.getUsername(), clientIp);
        new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrfTokenRepository))).onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        SessionPrincipal principal = (SessionPrincipal) authentication.getPrincipal();
        log.info("[登录处理]登录成功, realm={}, accountId={}, requestId={}", realm, principal.getId(),
                RequestIdFilter.getRequestId(request));
        return principal;
    }

    /**
     * 只清理当前端当前会话和旧 CSRF
     */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        csrfTokenRepository.saveToken(null, request, response);
        SecurityContextHolder.clearContext();
        if (request.getSession(false) != null) {
            request.getSession(false).invalidate();
        }
    }
}
