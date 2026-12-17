package com.shiwu.mall.common.security;

import java.util.regex.Pattern;

import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 为过滤链和方法授权拒绝统一记录最小审计字段
 */
@Slf4j
public final class SecurityAuditLogger {

    private static final Pattern AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");

    /**
     * 禁止实例化日志工具
     */
    private SecurityAuditLogger() {
    }

    /**
     * 不记录认证对象和凭证，仅记录账号与授权条件
     */
    public static void denied(HttpServletRequest request) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        Object value = authentication == null ? null : authentication.getPrincipal();
        SessionPrincipal principal = value instanceof SessionPrincipal sessionPrincipal ? sessionPrincipal : null;
        String realm = principal == null ? realm(request) : principal.getRealm();
        String accountId = principal == null ? "anonymous" : principal.getId();
        log.warn("[权限校验处理]权限不足, realm={}, accountId={}, permission={}, requestId={}",
                realm, accountId, permission(request), RequestIdFilter.getRequestId(request));
    }

    /**
     * 从已登记的路径判断请求身份域
     */
    private static String realm(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/api/admin/")) {
            return "ADMIN";
        }
        return path.startsWith("/api/h5/") ? "H5" : "UNKNOWN";
    }

    /**
     * 优先读取方法权限，否则按注册路径解析动作编码
     */
    private static String permission(HttpServletRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        if (handler instanceof HandlerMethod method) {
            PreAuthorize annotation = method.getMethodAnnotation(PreAuthorize.class);
            if (annotation != null) {
                var matcher = AUTHORITY.matcher(annotation.value());
                return matcher.find() ? matcher.group(1) : annotation.value();
            }
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return switch (path) {
            case "/api/admin/workbench/summary" -> "workbench:read";
            case "/api/admin/account/page" -> "admin:user:read";
            case "/api/admin/account/change-status" -> "admin:user:status";
            case "/api/admin/role/list" -> "admin:role:read";
            default -> "unregistered_api";
        };
    }
}
