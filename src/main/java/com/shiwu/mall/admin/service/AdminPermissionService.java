package com.shiwu.mall.admin.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.shiwu.mall.admin.dto.vo.MenuVO;
import com.shiwu.mall.admin.dto.vo.RoleVO;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionRevocationService;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 读取管理员角色权限与可见菜单
 */
@Service
@RequiredArgsConstructor
public class AdminPermissionService {

    private final JdbcTemplate jdbcTemplate;

    private final SessionRevocationService sessionRevocationService;

    /**
     * 查询账号启用角色编码
     */
    public List<String> roles(long userId) {
        return jdbcTemplate.queryForList("SELECT r.code FROM shiwu_admin_role r JOIN shiwu_admin_user_role ur ON ur.role_id=r.id "
                + "WHERE ur.user_id=? AND r.status=1 ORDER BY r.sort_order", String.class, userId);
    }

    /**
     * 合并所有启用角色授予的权限
     */
    public List<String> permissions(long userId) {
        return jdbcTemplate.queryForList("SELECT DISTINCT p.code FROM shiwu_admin_permission p "
                + "JOIN shiwu_admin_role_permission rp ON rp.permission_id=p.id "
                + "JOIN shiwu_admin_role r ON r.id=rp.role_id JOIN shiwu_admin_user_role ur ON ur.role_id=r.id "
                + "WHERE ur.user_id=? AND r.status=1 ORDER BY p.code", String.class, userId);
    }

    /**
     * 生成已授权且启用的静态路由菜单
     */
    public List<MenuVO> menus(List<String> permissions) {
        List<MenuNode> nodes = jdbcTemplate.query("SELECT id,parent_id,name,route_name,route_path,permission_code,status "
                + "FROM shiwu_admin_menu ORDER BY sort_order,id", (rs, row) -> {
                    MenuNode node = new MenuNode();
                    node.setId(rs.getLong("id"));
                    node.setParentId(rs.getObject("parent_id", Long.class));
                    node.setStatus(rs.getInt("status"));
                    node.setPermission(rs.getString("permission_code"));
                    MenuVO menuVO = new MenuVO();
                    menuVO.setId(rs.getString("id"));
                    menuVO.setName(rs.getString("name"));
                    menuVO.setRouteName(rs.getString("route_name"));
                    menuVO.setRoutePath(rs.getString("route_path"));
                    node.setData(menuVO);
                    return node;
                });
        Map<Long, MenuNode> indexed = new LinkedHashMap<>();
        for (MenuNode node : nodes) {
            indexed.put(node.getId(), node);
        }
        for (MenuNode node : nodes) {
            MenuNode parent = indexed.get(node.getParentId());
            if (parent != null) {
                parent.getChildren().add(node);
            }
        }
        List<MenuVO> menuVOs = new ArrayList<>();
        for (MenuNode node : nodes) {
            if (node.getParentId() == null || node.getParentId() == 0L) {
                MenuVO visibleMenuVO = visibleMenu(node, new HashSet<>(permissions), new HashSet<>());
                if (visibleMenuVO != null) {
                    menuVOs.add(visibleMenuVO);
                }
            }
        }
        return menuVOs;
    }

    /**
     * 递归保留可见叶子与祖先目录并拒绝循环和禁用父链
     */
    private MenuVO visibleMenu(MenuNode node, Set<String> permissions, Set<Long> visiting) {
        if (node.getStatus() != 1 || !visiting.add(node.getId())) {
            return null;
        }
        List<MenuVO> childMenuVOs = new ArrayList<>();
        for (MenuNode child : node.getChildren()) {
            MenuVO visibleMenuVO = visibleMenu(child, permissions, visiting);
            if (visibleMenuVO != null) {
                childMenuVOs.add(visibleMenuVO);
            }
        }
        visiting.remove(node.getId());
        if (!node.getChildren().isEmpty()) {
            if (childMenuVOs.isEmpty()) {
                return null;
            }
            node.getData().setChildren(childMenuVOs);
            return node.getData();
        }
        return node.getPermission() != null && permissions.contains(node.getPermission()) ? node.getData() : null;
    }

    /**
     * 保存构树所需的内部菜单元数据
     */
    @lombok.Data
    private static class MenuNode {

        private Long id;

        private Long parentId;

        private int status;

        private String permission;

        private MenuVO data;

        private List<MenuNode> children = new ArrayList<>();
    }

    /**
     * 查询角色及关联的权限编目
     */
    public List<RoleVO> list() {
        return jdbcTemplate.query("SELECT id,code,name,status FROM shiwu_admin_role ORDER BY sort_order", (rs, row) -> {
            RoleVO roleVO = new RoleVO();
            roleVO.setId(rs.getString("id"));
            roleVO.setCode(rs.getString("code"));
            roleVO.setName(rs.getString("name"));
            roleVO.setStatus(rs.getInt("status"));
            roleVO.setPermissionCodes(jdbcTemplate.queryForList("SELECT p.code FROM shiwu_admin_permission p "
                    + "JOIN shiwu_admin_role_permission rp ON rp.permission_id=p.id WHERE rp.role_id=? ORDER BY p.code",
                    String.class, rs.getLong("id")));
            return roleVO;
        });
    }

    /**
     * 撤销角色权限并在同一事务递增全部受影响账号版本
     */
    @Transactional
    public void revokePermission(long roleId, long permissionId) {
        Long superRoleId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_role WHERE code='SUPER_ADMIN' FOR UPDATE", Long.class);
        if (superRoleId != null && superRoleId == roleId) {
            throw new BusinessException(AdminErrorCode.BUILT_IN_SUPER_PERMISSION_PROTECTED);
        }
        List<String> affected = jdbcTemplate.queryForList("SELECT user_id FROM shiwu_admin_user_role WHERE role_id=?", String.class, roleId);
        jdbcTemplate.update("DELETE FROM shiwu_admin_role_permission WHERE role_id=? AND permission_id=?", roleId, permissionId);
        jdbcTemplate.update("UPDATE shiwu_admin_user SET auth_version=COALESCE(auth_version,0)+1,"
                + "update_time=CURRENT_TIMESTAMP,update_by='SYSTEM' "
                + "WHERE id IN (SELECT user_id FROM shiwu_admin_user_role WHERE role_id=?)", roleId);
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {

                    /**
                     * 事务提交后清理被撤权账号的旧会话
                     */
                    @Override
                    public void afterCommit() {
                        affected.forEach(id -> sessionRevocationService.revoke("ADMIN", id));
                    }
                });
    }
}
