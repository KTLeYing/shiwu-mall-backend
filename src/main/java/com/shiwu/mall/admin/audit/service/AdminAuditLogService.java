package com.shiwu.mall.admin.audit.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.shiwu.mall.admin.audit.event.AuditLogEvent;
import com.shiwu.mall.admin.dto.request.AuditQueryRequest;
import com.shiwu.mall.admin.dto.vo.AuditLogPageVO;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.mapper.AdminDataMapper;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 异步保存后台操作审计日志
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuditLogService {

    private final AdminDataMapper adminDataMapper;

    /**
     * 使用独立事务保存审计事件，失败不影响主业务
     */
    @Async("auditTaskExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveAsync(AuditLogEvent auditLogEvent) {
        try {
            adminDataMapper.insertAuditLog(IdGenerator.nextId(), auditLogEvent.getOperatorId(), auditLogEvent.getOperatorUsername(),
                    auditLogEvent.getOperatorRoleCodes(), auditLogEvent.getModule(), auditLogEvent.getAction(),
                    auditLogEvent.getTargetType(), auditLogEvent.getTargetId(), auditLogEvent.getOperationSummary(),
                    auditLogEvent.getRequestData(), auditLogEvent.getResultCode(), auditLogEvent.getResultMessage(),
                    auditLogEvent.getRequestId(), auditLogEvent.getUri(), auditLogEvent.getClientIp());
        } catch (RuntimeException exception) {
            log.error("[审计日志处理]审计记录保存失败, module={}, action={}, targetType={}, targetId={}, errorType={}",
                    auditLogEvent.getModule(), auditLogEvent.getAction(), auditLogEvent.getTargetType(),
                    auditLogEvent.getTargetId(), exception.getClass().getSimpleName());
        }
    }

    /**
     * 查询后台审计日志，仅超级管理员可以查看
     */
    public AuditLogPageVO page(AuditQueryRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        String module = request.getModule() == null ? "" : request.getModule().trim();
        List<String> actions = request.getActions() == null ? new ArrayList<>() :
                request.getActions().stream().filter(Objects::nonNull).map(String::trim)
                        .filter(value -> !value.isBlank()).distinct().toList();
        if (actions.isEmpty() && request.getAction() != null && !request.getAction().isBlank()) {
            actions = List.of(request.getAction().trim());
        }
        actions = actions.stream().filter(this::validAction).toList();
        String operatorUsername = request.getOperatorUsername() == null ? "" : request.getOperatorUsername().trim();
        String uri = request.getUri() == null ? "" : request.getUri().trim();
        long total = adminDataMapper.countAuditLogs(module, actions, operatorUsername, uri);
        int offset = (request.getPage() - 1) * request.getPageSize();
        var records = adminDataMapper.selectAuditLogs(module, actions, operatorUsername, uri, request.getPageSize(), offset);
        AuditLogPageVO pageVO = new AuditLogPageVO();
        pageVO.setPage(request.getPage());
        pageVO.setPageSize(request.getPageSize());
        pageVO.setTotal(total);
        pageVO.setRecords(records);
        return pageVO;
    }

    /**
     * 校验当前会话是否为超级管理员
     */
    private void requireSuperAdmin(SessionPrincipal principal) {
        if (principal == null || !principal.getRoleCodes().contains("SUPER_ADMIN")) {
            throw new BusinessException(AdminErrorCode.SUPER_ADMIN_REQUIRED);
        }
    }

    /**
     * 校验动作编码是否属于当前枚举
     */
    private boolean validAction(String action) {
        return Arrays.stream(AdminAuditActionEnum.values())
                .anyMatch(item -> item.getCode().equals(action));
    }
}
