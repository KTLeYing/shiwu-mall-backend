package com.shiwu.mall.admin.service;

import java.util.List;

import com.shiwu.mall.admin.dto.vo.AccountVO;
import com.shiwu.mall.admin.dto.vo.PageVO;
import com.shiwu.mall.admin.dto.vo.SummaryVO;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.common.exception.BusinessException;

import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class AdminManagementService {

    private final JdbcTemplate jdbcTemplate;

    private final AdminPermissionService adminPermissionService;

    @Qualifier("adminSessionRepository")
    private final RedisIndexedSessionRepository adminSessionRepository;

    /**
     * 返回当前模块真实概况
     */
    public SummaryVO summary() {
        SummaryVO summaryVO = new SummaryVO();
        summaryVO.setAdminCount(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_user", Long.class));
        summaryVO.setEnabledAdminCount(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_user WHERE status=1", Long.class));
        summaryVO.setRoleCount(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role", Long.class));
        return summaryVO;
    }

    /**
     * 分页返回最小管理员信息
     */
    public PageVO page(int page, int pageSize) {
        PageVO pageVO = new PageVO();
        pageVO.setPage(page);
        pageVO.setPageSize(pageSize);
        pageVO.setTotal(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_user", Long.class));
        pageVO.setRecords(jdbcTemplate.query("SELECT id,username,display_name,status FROM shiwu_admin_user ORDER BY id LIMIT ? OFFSET ?",
                (rs, row) -> {
                    AccountVO accountVO = new AccountVO();
                    accountVO.setId(rs.getString("id"));
                    accountVO.setUsername(rs.getString("username"));
                    accountVO.setDisplayName(rs.getString("display_name"));
                    accountVO.setStatus(rs.getInt("status"));
                    accountVO.setRoleCodes(adminPermissionService.roles(rs.getLong("id")));
                    return accountVO;
                }, pageSize, ((long) page - 1) * pageSize));
        return pageVO;
    }

    /**
     * 锁定超级管理员角色以串行化最后超管检查
     */
    @Transactional
    public void changeStatus(String operatorId, String userId, int status, String requestId) {
        long operatorAccountId = Long.parseLong(operatorId);
        long targetAccountId = Long.parseLong(userId);
        String canonicalTargetId = Long.toString(targetAccountId);
        jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_role WHERE code='SUPER_ADMIN' FOR UPDATE", Long.class);
        List<Integer> statuses = jdbcTemplate.queryForList("SELECT status FROM shiwu_admin_user WHERE id=? FOR UPDATE", Integer.class, targetAccountId);
        if (statuses.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ACCOUNT_NOT_FOUND);
        }
        if (status == 0 && operatorAccountId == targetAccountId) {
            throw new BusinessException(AdminErrorCode.SELF_DISABLE_NOT_ALLOWED);
        }
        if (status == 0 && Integer.valueOf(1).equals(statuses.get(0)) && adminPermissionService.roles(targetAccountId).contains("SUPER_ADMIN")) {
            List<Long> enabled = jdbcTemplate.queryForList("SELECT u.id FROM shiwu_admin_user u "
                    + "JOIN shiwu_admin_user_role ur ON ur.user_id=u.id JOIN shiwu_admin_role r ON r.id=ur.role_id "
                    + "WHERE u.status=1 AND r.status=1 AND r.code='SUPER_ADMIN' FOR UPDATE", Long.class);
            if (enabled.size() <= 1) {
                throw new BusinessException(AdminErrorCode.LAST_SUPER_ADMIN);
            }
        }
        if (Integer.valueOf(status).equals(statuses.get(0))) {
            return;
        }
        jdbcTemplate.update("UPDATE shiwu_admin_user SET status=?,auth_version=COALESCE(auth_version,0)+1,"
                + "update_time=CURRENT_TIMESTAMP,update_by=? WHERE id=?", status, Long.toString(operatorAccountId), targetAccountId);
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
}
