package com.shiwu.mall.admin.audit.aspect;

import java.lang.reflect.Parameter;
import java.util.Arrays;
import java.util.List;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.audit.event.AuditLogEvent;
import com.shiwu.mall.admin.audit.service.AdminAuditLogService;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.HttpLogSanitizer;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

import tools.jackson.databind.json.JsonMapper;

/**
 * 通过横向切面统一采集后台业务操作审计信息
 */
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class AdminAuditAspect {

    private final AdminAuditLogService adminAuditLogService;

    private final JsonMapper jsonMapper;

    private final HttpLogSanitizer httpLogSanitizer;

    /**
     * 包围标记了审计注解的后台业务方法
     */
    @Around("@annotation(auditOperation)")
    public Object around(ProceedingJoinPoint joinPoint, AuditOperation auditOperation) throws Throwable {
        AuditLogEvent baseEvent = baseEvent(joinPoint, auditOperation);
        if (auditOperation.resolveSaveAction() && baseEvent.getTargetId().isBlank()) {
            baseEvent.setAction(AdminAuditActionEnum.CREATE.getCode());
        }
        try {
            Object result = joinPoint.proceed();
            if (auditOperation.resolveSaveAction() && baseEvent.getTargetId().isBlank() && result instanceof String targetId) {
                baseEvent.setTargetId(targetId);
            }
            baseEvent.setResultCode(0);
            baseEvent.setResultMessage("操作成功");
            publishAfterCommit(baseEvent);
            return result;
        } catch (BusinessException exception) {
            baseEvent.setResultCode(exception.getErrorCode().getCode());
            baseEvent.setResultMessage(exception.getErrorCode().getMessage());
            adminAuditLogService.saveAsync(baseEvent);
            throw exception;
        } catch (Throwable exception) {
            baseEvent.setResultCode(-1);
            baseEvent.setResultMessage("系统异常");
            adminAuditLogService.saveAsync(baseEvent);
            throw exception;
        }
    }

    /**
     * 组装操作人、请求和目标信息
     */
    private AuditLogEvent baseEvent(ProceedingJoinPoint joinPoint, AuditOperation auditOperation) {
        AuditLogEvent auditLogEvent = new AuditLogEvent();
        SessionPrincipal principal = principal();
        auditLogEvent.setOperatorId(principal == null ? "" : principal.getId());
        auditLogEvent.setOperatorUsername(principal == null ? "" : principal.getUsername());
        auditLogEvent.setOperatorRoleCodes(principal == null || principal.getRoleCodes() == null
                ? "" : String.join(",", principal.getRoleCodes()));
        auditLogEvent.setModule(auditOperation.module().getCode());
        auditLogEvent.setAction(auditOperation.action().getCode());
        auditLogEvent.setTargetType(auditOperation.targetType().getCode());
        auditLogEvent.setTargetId(targetId(joinPoint, auditOperation.targetIdField()));
        auditLogEvent.setOperationSummary(auditOperation.summary());
        auditLogEvent.setRequestData(requestData(joinPoint));
        auditLogEvent.setRequestId(MDC.get(RequestIdFilter.MDC_KEY));
        auditLogEvent.setUri(uri());
        auditLogEvent.setClientIp(clientIp());
        return auditLogEvent;
    }

    /**
     * 事务提交后异步发送成功审计事件
     */
    private void publishAfterCommit(AuditLogEvent auditLogEvent) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            adminAuditLogService.saveAsync(auditLogEvent);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            /**
             * 主业务提交后再保存成功审计
             */
            @Override
            public void afterCommit() {
                adminAuditLogService.saveAsync(auditLogEvent);
            }
        });
    }

    /**
     * 获取当前登录的管理员身份
     */
    private SessionPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionPrincipal sessionPrincipal) {
            return sessionPrincipal;
        }
        return null;
    }

    /**
     * 从方法参数或请求对象中提取目标ID
     */
    private String targetId(ProceedingJoinPoint joinPoint, String targetIdField) {
        if (targetIdField.isBlank()) {
            return "";
        }
        Object[] arguments = joinPoint.getArgs();
        Parameter[] parameters = ((MethodSignature) joinPoint.getSignature()).getMethod().getParameters();
        for (int index = 0; index < arguments.length && index < parameters.length; index++) {
            if (targetIdField.equals(parameters[index].getName())) {
                return value(arguments[index]);
            }
        }
        for (Object argument : arguments) {
            if (argument != null && !isInfrastructureArgument(argument)) {
                try {
                    BeanWrapperImpl beanWrapper = new BeanWrapperImpl(argument);
                    if (beanWrapper.isReadableProperty(targetIdField)) {
                        return value(beanWrapper.getPropertyValue(targetIdField));
                    }
                } catch (RuntimeException ignored) {
                    // 目标字段无法读取时保留空值，不能影响主业务
                }
            }
        }
        return "";
    }

    /**
     * 将请求对象转换为脱敏后的 JSON
     */
    private String requestData(ProceedingJoinPoint joinPoint) {
        List<Object> businessArguments = Arrays.stream(joinPoint.getArgs())
                .filter(argument -> argument != null && !isInfrastructureArgument(argument)).toList();
        Object payload = businessArguments.size() == 1 ? businessArguments.get(0) : businessArguments;
        try {
            byte[] json = jsonMapper.writeValueAsBytes(payload);
            return httpLogSanitizer.sanitizeBody(json, "application/json", false);
        } catch (RuntimeException exception) {
            return "[审计请求数据序列化失败]";
        }
    }

    /**
     * 判断参数是否属于基础设施对象，避免记录请求、响应和会话对象
     */
    private boolean isInfrastructureArgument(Object argument) {
        return argument instanceof HttpServletRequest || argument instanceof HttpServletResponse
                || argument instanceof SessionPrincipal;
    }

    /**
     * 获取客户端IP
     */
    private String clientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "" : attributes.getRequest().getRemoteAddr();
    }

    /**
     * 获取当前请求路径
     */
    private String uri() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "" : attributes.getRequest().getRequestURI();
    }

    /**
     * 统一转换目标ID
     */
    private String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
