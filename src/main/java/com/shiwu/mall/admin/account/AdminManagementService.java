package com.shiwu.mall.admin.account;

import java.util.List;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.permission.AdminPermissionService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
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
public class AdminManagementService {

    private final JdbcTemplate jdbc;

    private final AdminPermissionService permissions;

    private final RedisIndexedSessionRepository sessions;

    /**
     * 注入数据库和仅管理端的会话索引
     */
    public AdminManagementService(JdbcTemplate jdbc, AdminPermissionService permissions,
            @Qualifier("adminSessionRepository") RedisIndexedSessionRepository sessions) {
        this.jdbc = jdbc;
        this.permissions = permissions;
        this.sessions = sessions;
    }

    /**
     * 返回当前模块真实概况
     */
    public SummaryResponse summary() {
        SummaryResponse response = new SummaryResponse();
        response.setAdminCount(jdbc.queryForObject("SELECT COUNT(*) FROM admin_user", Long.class));
        response.setEnabledAdminCount(jdbc.queryForObject("SELECT COUNT(*) FROM admin_user WHERE status=1", Long.class));
        response.setRoleCount(jdbc.queryForObject("SELECT COUNT(*) FROM admin_role", Long.class));
        return response;
    }

    /**
     * 分页返回最小管理员信息
     */
    public PageResponse page(int page, int pageSize) {
        PageResponse response = new PageResponse();
        response.setPage(page);
        response.setPageSize(pageSize);
        response.setTotal(jdbc.queryForObject("SELECT COUNT(*) FROM admin_user", Long.class));
        response.setRecords(jdbc.query("SELECT id,username,display_name,status FROM admin_user ORDER BY id LIMIT ? OFFSET ?",
                (rs, row) -> {
                    AccountResponse account = new AccountResponse();
                    account.setId(rs.getString("id"));
                    account.setUsername(rs.getString("username"));
                    account.setDisplayName(rs.getString("display_name"));
                    account.setStatus(rs.getInt("status"));
                    account.setRoleCodes(permissions.roles(rs.getLong("id")));
                    return account;
                }, pageSize, ((long) page - 1) * pageSize));
        return response;
    }

    /**
     * 锁定超级管理员角色以串行化最后超管检查
     */
    @Transactional
    public void changeStatus(String operatorId, String userId, int status, String requestId) {
        long operatorAccountId = Long.parseLong(operatorId);
        long targetAccountId = Long.parseLong(userId);
        String canonicalTargetId = Long.toString(targetAccountId);
        jdbc.queryForObject("SELECT id FROM admin_role WHERE code='SUPER_ADMIN' FOR UPDATE", Long.class);
        List<Integer> statuses = jdbc.queryForList("SELECT status FROM admin_user WHERE id=? FOR UPDATE", Integer.class, targetAccountId);
        if (statuses.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ACCOUNT_NOT_FOUND);
        }
        if (status == 0 && operatorAccountId == targetAccountId) {
            throw new BusinessException(AdminErrorCode.SELF_DISABLE_NOT_ALLOWED);
        }
        if (status == 0 && statuses.get(0) == 1 && permissions.roles(targetAccountId).contains("SUPER_ADMIN")) {
            List<Long> enabled = jdbc.queryForList("SELECT u.id FROM admin_user u "
                    + "JOIN admin_user_role ur ON ur.user_id=u.id JOIN admin_role r ON r.id=ur.role_id "
                    + "WHERE u.status=1 AND r.status=1 AND r.code='SUPER_ADMIN' FOR UPDATE", Long.class);
            if (enabled.size() <= 1) {
                throw new BusinessException(AdminErrorCode.LAST_SUPER_ADMIN);
            }
        }
        if (statuses.get(0) == status) {
            return;
        }
        jdbc.update("UPDATE admin_user SET status=?,auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP(3) WHERE id=?",
                status, targetAccountId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            /**
             * 提交后尝试清除旧会话，失败仍由版本检查兜底
             */
            @Override
            public void afterCommit() {
                try {
                    sessions.findByPrincipalName("ADMIN:" + canonicalTargetId).keySet().forEach(sessions::deleteById);
                } catch (RuntimeException exception) {
                    log.error("[会话处理]账号旧会话清理失败, realm={}, accountId={}, errorType={}",
                            "ADMIN", canonicalTargetId, exception.getClass().getSimpleName());
                }
            }
        });
        log.info("[账号状态处理]账号状态变更, operatorId={}, targetId={}, status={}, requestId={}",
                operatorAccountId, canonicalTargetId, status, requestId);
    }
}
