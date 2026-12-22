package com.shiwu.mall.admin.service;

import java.util.List;

import com.shiwu.mall.admin.dto.request.AssignAdminRolesRequest;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.admin.dto.request.CreateAdminRequest;
import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.dto.vo.AccountVO;
import com.shiwu.mall.admin.dto.vo.PageVO;
import com.shiwu.mall.admin.dto.vo.SummaryVO;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.mapper.AdminDataMapper;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.CredentialRules;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 提供管理员查询与受并发保护的状态变更
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminManagementService {

    private final AdminDataMapper adminDataMapper;

    private final AdminPermissionService adminPermissionService;

    private final PasswordEncoder passwordEncoder;

    @Qualifier("adminSessionRepository")
    private final RedisIndexedSessionRepository adminSessionRepository;

    /**
     * 返回当前模块真实概况
     */
    public SummaryVO summary() {
        SummaryVO summaryVO = new SummaryVO();
        summaryVO.setAdminCount(adminDataMapper.countAdmins());
        summaryVO.setEnabledAdminCount(adminDataMapper.countEnabledAdmins());
        summaryVO.setRoleCount(adminDataMapper.countRoles());
        return summaryVO;
    }

    /**
     * 分页返回最小管理员信息
     */
    public PageVO page(int page, int pageSize) {
        PageVO pageVO = new PageVO();
        pageVO.setPage(page);
        pageVO.setPageSize(pageSize);
        pageVO.setTotal(adminDataMapper.countAdmins());
        pageVO.setRecords(adminDataMapper.selectAdminPage(pageSize, ((long) page - 1) * pageSize).stream().map(row -> {
                    AccountVO accountVO = new AccountVO();
                    long accountId = row.getId();
                    accountVO.setId(Long.toString(accountId));
                    accountVO.setUsername(row.getUsername());
                    accountVO.setDisplayName(row.getDisplayName());
                    accountVO.setStatus(row.getStatus());
                    accountVO.setCreateTime(row.getCreateTime());
                    accountVO.setUpdateTime(row.getUpdateTime());
                    accountVO.setRoleCodes(adminPermissionService.roles(accountId));
                    return accountVO;
                }).toList());
        return pageVO;
    }

    /**
     * 创建后台管理员账号，仅超级管理员可以操作
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.CREATE, targetType = AdminAuditTargetEnum.ADMIN_USER, summary = "新增后台管理员")
    public void createAccount(CreateAdminRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        String username = CredentialRules.normalize(request.getUsername());
        long accountId = IdGenerator.nextId();
        try {
            adminDataMapper.insertAdmin(accountId, username, passwordEncoder.encode(request.getPassword()),
                    request.getDisplayName().trim(), principal.getId());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(AdminErrorCode.ADMIN_USERNAME_EXISTS);
        }
        log.info("[账号管理处理]后台账号创建成功, operatorId={}, accountId={}, username={}",
                principal.getId(), accountId, username);
    }

    /**
     * 覆盖管理员角色授权，仅超级管理员可以操作
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.ADMIN_USER, targetIdField = "userId",
            summary = "给后台管理员分配角色")
    public void assignRoles(AssignAdminRolesRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        long targetAccountId = parseAccountId(request.getUserId());
        if (Long.toString(targetAccountId).equals(principal.getId())) {
            throw new BusinessException(AdminErrorCode.SELF_ROLE_CHANGE_NOT_ALLOWED);
        }
        if (adminDataMapper.countAdminById(targetAccountId) == 0) {
            throw new BusinessException(AdminErrorCode.ACCOUNT_NOT_FOUND);
        }
        List<Long> roleIds = request.getRoleIds().stream().map(this::parseAccountId).distinct().toList();
        List<Long> enabledRoleIds = adminDataMapper.selectEnabledRoleIds(roleIds);
        if (enabledRoleIds.size() != roleIds.size()) {
            throw new BusinessException(AdminErrorCode.ROLE_ASSIGNMENT_INVALID);
        }
        adminDataMapper.deleteUserRoles(targetAccountId);
        for (Long roleId : roleIds) {
            adminDataMapper.insertUserRole(IdGenerator.nextId(), targetAccountId, roleId, principal.getId());
        }
        adminDataMapper.incrementAdminAuthVersion(targetAccountId, principal.getId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            /**
             * 授权提交后清理账号旧会话
             */
            @Override
            public void afterCommit() {
                try {
                    adminSessionRepository.findByPrincipalName("ADMIN:" + targetAccountId).keySet()
                            .forEach(adminSessionRepository::deleteById);
                } catch (RuntimeException exception) {
                    log.error("[授权处理]账号旧会话清理失败, accountId={}, errorType={}", targetAccountId,
                            exception.getClass().getSimpleName());
                }
            }
        });
        log.info("[授权处理]后台账号角色更新成功, operatorId={}, accountId={}, roleCount={}",
                principal.getId(), targetAccountId, roleIds.size());
    }

    /**
     * 锁定超级管理员角色以串行化最后超管检查
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.ADMIN_USER, targetIdField = "userId",
            summary = "修改后台管理员状态")
    public void changeStatus(String operatorId, String userId, int status, String requestId) {
        long operatorAccountId = Long.parseLong(operatorId);
        long targetAccountId = Long.parseLong(userId);
        String canonicalTargetId = Long.toString(targetAccountId);
        adminDataMapper.selectSuperAdminRoleIdForUpdate();
        List<Integer> statuses = adminDataMapper.selectAdminStatusForUpdate(targetAccountId);
        if (statuses.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ACCOUNT_NOT_FOUND);
        }
        if (status == 0 && operatorAccountId == targetAccountId) {
            throw new BusinessException(AdminErrorCode.SELF_DISABLE_NOT_ALLOWED);
        }
        if (status == 0 && Integer.valueOf(1).equals(statuses.get(0)) && adminPermissionService.roles(targetAccountId).contains("SUPER_ADMIN")) {
            List<Long> enabled = adminDataMapper.selectEnabledSuperAdminIds();
            if (enabled.size() <= 1) {
                throw new BusinessException(AdminErrorCode.LAST_SUPER_ADMIN);
            }
        }
        if (Integer.valueOf(status).equals(statuses.get(0))) {
            return;
        }
        adminDataMapper.updateAdminStatus(targetAccountId, status, Long.toString(operatorAccountId));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            /**
             * 提交后尝试清除旧会话，失败仍由版本检查兜底
             */
            @Override
            public void afterCommit() {
                try {
                    adminSessionRepository.findByPrincipalName("ADMIN:" + canonicalTargetId).keySet().forEach(adminSessionRepository::deleteById);
                } catch (RuntimeException exception) {
                    log.error("[会话处理]账号旧会话清理失败, realm={}, accountId={}, errorType={}",
                            "ADMIN", canonicalTargetId, exception.getClass().getSimpleName());
                }
            }
        });
        log.info("[账号状态处理]账号状态变更, operatorId={}, targetId={}, status={}, requestId={}",
                operatorAccountId, canonicalTargetId, status, requestId);
    }

    /**
     * 校验当前会话必须属于超级管理员
     */
    private void requireSuperAdmin(SessionPrincipal principal) {
        if (principal == null || !principal.getRoleCodes().contains("SUPER_ADMIN")) {
            throw new BusinessException(AdminErrorCode.SUPER_ADMIN_REQUIRED);
        }
    }

    /**
     * 解析管理员或角色 ID
     */
    private long parseAccountId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new BusinessException(AdminErrorCode.ROLE_ASSIGNMENT_INVALID);
        }
    }
}
