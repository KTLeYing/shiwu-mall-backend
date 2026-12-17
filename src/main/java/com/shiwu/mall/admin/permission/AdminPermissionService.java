package com.shiwu.mall.admin.permission;

import java.util.List;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.dto.MenuResponse;
import com.shiwu.mall.common.security.dto.RoleResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 读取管理员角色权限与可见菜单
 */
@Service
public class AdminPermissionService {

    private final JdbcTemplate jdbc;

    private final com.shiwu.mall.common.security.SessionRevocationService revocation;

    /**
     * 注入授权数据库访问入口
     */
    public AdminPermissionService(JdbcTemplate jdbc, com.shiwu.mall.common.security.SessionRevocationService revocation) {
        this.jdbc = jdbc;
        this.revocation = revocation;
    }

    /**
     * 查询账号启用角色编码
     */
    public List<String> roles(long userId) {
        return jdbc.queryForList("SELECT r.code FROM admin_role r JOIN admin_user_role ur ON ur.role_id=r.id "
                + "WHERE ur.user_id=? AND r.status=1 ORDER BY r.sort_order", String.class, userId);
    }

    /**
     * 合并所有启用角色授予的权限
     */
    public List<String> permissions(long userId) {
        return jdbc.queryForList("SELECT DISTINCT p.code FROM admin_permission p "
                + "JOIN admin_role_permission rp ON rp.permission_id=p.id "
                + "JOIN admin_role r ON r.id=rp.role_id JOIN admin_user_role ur ON ur.role_id=r.id "
                + "WHERE ur.user_id=? AND r.status=1 ORDER BY p.code", String.class, userId);
    }

    /**
     * 生成已授权且启用的静态路由菜单
     */
    public List<MenuResponse> menus(List<String> permissions) {
        List<MenuNode> nodes = jdbc.query("SELECT id,parent_id,name,route_name,route_path,permission_code,status "
                + "FROM admin_menu ORDER BY sort_order,id", (rs, row) -> {
                    MenuNode node = new MenuNode();
                    node.setId(rs.getLong("id"));
                    node.setParentId(rs.getObject("parent_id", Long.class));
                    node.setStatus(rs.getInt("status"));
                    node.setPermission(rs.getString("permission_code"));
                    MenuResponse menu = new MenuResponse();
                    menu.setId(rs.getString("id"));
                    menu.setName(rs.getString("name"));
                    menu.setRouteName(rs.getString("route_name"));
                    menu.setRoutePath(rs.getString("route_path"));
                    node.setData(menu);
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
        List<MenuResponse> result = new ArrayList<>();
        for (MenuNode node : nodes) {
            if (node.getParentId() == null) {
                MenuResponse visible = visibleMenu(node, new HashSet<>(permissions), new HashSet<>());
                if (visible != null) {
                    result.add(visible);
                }
            }
        }
        return result;
    }

    /**
     * 递归保留可见叶子与祖先目录并拒绝循环和禁用父链
     */
    private MenuResponse visibleMenu(MenuNode node, Set<String> permissions, Set<Long> visiting) {
        if (node.getStatus() != 1 || !visiting.add(node.getId())) {
            return null;
        }
        List<MenuResponse> children = new ArrayList<>();
        for (MenuNode child : node.getChildren()) {
            MenuResponse visible = visibleMenu(child, permissions, visiting);
            if (visible != null) {
                children.add(visible);
            }
        }
        visiting.remove(node.getId());
        if (!node.getChildren().isEmpty()) {
            if (children.isEmpty()) {
                return null;
            }
            node.getData().setChildren(children);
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

        private MenuResponse data;

        private List<MenuNode> children = new ArrayList<>();
    }

    /**
     * 查询角色及关联的权限编目
     */
    public List<RoleResponse> list() {
        return jdbc.query("SELECT id,code,name,status FROM admin_role ORDER BY sort_order", (rs, row) -> {
            RoleResponse role = new RoleResponse();
            role.setId(rs.getString("id"));
            role.setCode(rs.getString("code"));
            role.setName(rs.getString("name"));
            role.setStatus(rs.getInt("status"));
            role.setPermissionCodes(jdbc.queryForList("SELECT p.code FROM admin_permission p "
                    + "JOIN admin_role_permission rp ON rp.permission_id=p.id WHERE rp.role_id=? ORDER BY p.code",
                    String.class, rs.getLong("id")));
            return role;
        });
    }

    /**
     * 撤销角色权限并在同一事务递增全部受影响账号版本
     */
    @Transactional
    public void revokePermission(long roleId, long permissionId) {
        Long superRoleId = jdbc.queryForObject("SELECT id FROM admin_role WHERE code='SUPER_ADMIN' FOR UPDATE", Long.class);
        if (superRoleId != null && superRoleId == roleId) {
            throw new BusinessException(AdminErrorCode.BUILT_IN_SUPER_PERMISSION_PROTECTED);
        }
        List<String> affected = jdbc.queryForList("SELECT user_id FROM admin_user_role WHERE role_id=?", String.class, roleId);
        jdbc.update("DELETE FROM admin_role_permission WHERE role_id=? AND permission_id=?", roleId, permissionId);
        jdbc.update("UPDATE admin_user SET auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP(3) "
                + "WHERE id IN (SELECT user_id FROM admin_user_role WHERE role_id=?)", roleId);
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {

                    /**
                     * 事务提交后清理被撤权账号的旧会话
                     */
                    @Override
                    public void afterCommit() {
                        affected.forEach(id -> revocation.revoke("ADMIN", id));
                    }
                });
    }
}
