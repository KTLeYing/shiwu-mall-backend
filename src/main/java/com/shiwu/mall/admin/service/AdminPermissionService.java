package com.shiwu.mall.admin.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.dto.request.MenuSaveRequest;
import com.shiwu.mall.admin.dto.request.PermissionSaveRequest;
import com.shiwu.mall.admin.dto.request.RolePermissionRequest;
import com.shiwu.mall.admin.dto.request.RoleSaveRequest;
import com.shiwu.mall.admin.dto.vo.AdminMenuVO;
import com.shiwu.mall.admin.dto.vo.AdminOptionsVO;
import com.shiwu.mall.admin.dto.vo.EnumOptionVO;
import com.shiwu.mall.admin.dto.vo.MenuVO;
import com.shiwu.mall.admin.dto.vo.PermissionVO;
import com.shiwu.mall.admin.dto.vo.RoleVO;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminMenuTypeEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.mapper.AdminDataMapper;
import com.shiwu.mall.admin.mapper.row.AdminMenuRow;
import com.shiwu.mall.admin.mapper.row.AdminPermissionLockRow;
import com.shiwu.mall.admin.mapper.row.AdminRoleLockRow;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.security.SessionRevocationService;
import com.shiwu.mall.common.util.IdGenerator;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

/**
 * 读取管理员角色权限与可见菜单
 */
@Service
@RequiredArgsConstructor
public class AdminPermissionService {

    private final AdminDataMapper adminDataMapper;

    private final SessionRevocationService sessionRevocationService;

    /**
     * 查询账号启用角色编码
     */
    public List<String> roles(long userId) {
        return adminDataMapper.selectRoleCodes(userId);
    }

    /**
     * 合并所有启用角色授予的权限
     */
    public List<String> permissions(long userId) {
        return adminDataMapper.selectPermissionCodes(userId);
    }

    /**
     * 生成已授权且启用的静态路由菜单
     */
    public List<MenuVO> menus(List<String> permissions) {
        List<MenuNode> nodes = adminDataMapper.selectMenuNodes().stream().map(row -> {
                    MenuNode node = new MenuNode();
                    node.setId(row.getId());
                    node.setParentId(row.getParentId());
                    node.setStatus(row.getStatus());
                    node.setPermission(row.getPermissionCode());
                    MenuVO menuVO = new MenuVO();
                    menuVO.setId(Long.toString(node.getId()));
                    menuVO.setName(row.getName());
                    menuVO.setModule(row.getModule());
                    menuVO.setRouteName(row.getRouteName());
                    menuVO.setRoutePath(row.getRoutePath());
                    node.setData(menuVO);
                    return node;
                }).toList();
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
    @Data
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
    public List<RoleVO> list(SessionPrincipal principal) {
        requireSuperAdmin(principal);
        return adminDataMapper.selectRoles().stream().map(row -> {
            RoleVO roleVO = new RoleVO();
            long roleId = row.getId();
            roleVO.setId(Long.toString(roleId));
            roleVO.setCode(row.getCode());
            roleVO.setName(row.getName());
            roleVO.setStatus(row.getStatus());
            roleVO.setSortOrder(row.getSortOrder());
            roleVO.setCreateTime(row.getCreateTime());
            roleVO.setUpdateTime(row.getUpdateTime());
            roleVO.setPermissionCodes(adminDataMapper.selectRolePermissionCodes(roleId));
            return roleVO;
        }).toList();
    }

    /**
     * 撤销角色权限并在同一事务递增全部受影响账号版本
     */
    @Transactional
    public void revokePermission(long roleId, long permissionId) {
        Long superRoleId = adminDataMapper.selectSuperAdminRoleIdForUpdate();
        if (superRoleId != null && superRoleId == roleId) {
            throw new BusinessException(AdminErrorCode.BUILT_IN_SUPER_PERMISSION_PROTECTED);
        }
        List<String> affected = adminDataMapper.selectRoleUserIds(roleId);
        adminDataMapper.deleteRolePermission(roleId, permissionId);
        bumpUserVersions(affected, "SYSTEM");
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    /**
                     * 事务提交后清理被撤权账号的旧会话
                     */
                    @Override
                    public void afterCommit() {
                        affected.forEach(id -> sessionRevocationService.revoke("ADMIN", id));
                    }
                });
    }

    /**
     * 查询完整权限编目
     */
    public List<PermissionVO> permissions(SessionPrincipal principal) {
        requireSuperAdmin(principal);
        return adminDataMapper.selectPermissions().stream().map(row -> {
                    PermissionVO permissionVO = new PermissionVO();
                    permissionVO.setId(Long.toString(row.getId()));
                    permissionVO.setCode(row.getCode());
                    permissionVO.setName(row.getName());
                    permissionVO.setModule(row.getModule());
                    permissionVO.setDescription(row.getDescription());
                    permissionVO.setCreateTime(row.getCreateTime());
                    permissionVO.setUpdateTime(row.getUpdateTime());
                    return permissionVO;
                }).toList();
    }

    /**
     * 查询后台公共枚举选项
     */
    public AdminOptionsVO options(SessionPrincipal principal) {
        requireSuperAdmin(principal);
        AdminOptionsVO adminOptionsVO = new AdminOptionsVO();
        adminOptionsVO.setModules(Arrays.stream(AdminModuleEnum.values())
                .map(item -> new EnumOptionVO(item.getCode(), item.getDesc())).toList());
        adminOptionsVO.setAuditActions(Arrays.stream(AdminAuditActionEnum.values())
                .map(item -> new EnumOptionVO(item.getCode(), item.getDesc())).toList());
        adminOptionsVO.setAuditTargets(Arrays.stream(AdminAuditTargetEnum.values())
                .map(item -> new EnumOptionVO(item.getCode(), item.getDesc())).toList());
        adminOptionsVO.setMenuTypes(Arrays.stream(AdminMenuTypeEnum.values())
                .map(item -> new EnumOptionVO(item.getCode(), item.getDesc())).toList());
        return adminOptionsVO;
    }

    /**
     * 查询菜单管理所需的完整数据
     */
    public List<AdminMenuVO> adminMenus(SessionPrincipal principal) {
        requireSuperAdmin(principal);
        return adminDataMapper.selectAdminMenus().stream().map(row -> {
                    AdminMenuVO adminMenuVO = new AdminMenuVO();
                    adminMenuVO.setId(Long.toString(row.getId()));
                    adminMenuVO.setParentId(row.getParentId() == null ? "" : Long.toString(row.getParentId()));
                    adminMenuVO.setName(row.getName());
                    adminMenuVO.setModule(row.getModule());
                    adminMenuVO.setMenuType(AdminMenuTypeEnum.fromRoutePath(row.getRoutePath()).getCode());
                    adminMenuVO.setRouteName(row.getRouteName());
                    adminMenuVO.setRoutePath(row.getRoutePath());
                    adminMenuVO.setPermissionCode(row.getPermissionCode());
                    adminMenuVO.setSortOrder(row.getSortOrder());
                    adminMenuVO.setStatus(row.getStatus());
                    adminMenuVO.setCreateTime(row.getCreateTime());
                    adminMenuVO.setUpdateTime(row.getUpdateTime());
                    return adminMenuVO;
                }).toList();
    }

    /**
     * 新增或编辑角色，内置角色只允许维护展示属性
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.ROLE, targetIdField = "id",
            summary = "保存后台角色")
    public void saveRole(RoleSaveRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        Long roleId = parseOptionalId(request.getId());
        String code = request.getCode().trim();
        String name = request.getName().trim();
        if (roleId == null) {
            Long id = IdGenerator.nextId();
            try {
                adminDataMapper.insertRole(id, code, name, request.getStatus(), request.getSortOrder(), principal.getId());
            } catch (DuplicateKeyException exception) {
                throw new BusinessException(AdminErrorCode.ROLE_CODE_EXISTS);
            }
            return;
        }
        List<AdminRoleLockRow> rows = adminDataMapper.selectRoleForUpdate(roleId);
        if (rows.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ROLE_NOT_FOUND);
        }
        boolean builtIn = Integer.valueOf(1).equals(rows.get(0).getBuiltIn());
        String existingCode = rows.get(0).getCode();
        if (builtIn && !existingCode.equals(code)) {
            throw new BusinessException(AdminErrorCode.BUILT_IN_ROLE_PROTECTED);
        }
        try {
            adminDataMapper.updateRole(roleId, existingCode, name, request.getStatus(), request.getSortOrder(), principal.getId());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(AdminErrorCode.ROLE_CODE_EXISTS);
        }
        bumpRoleUsers(roleId);
    }

    /**
     * 修改角色启用状态并保护超级管理员安全边界
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.ROLE, targetIdField = "roleIdText",
            summary = "修改后台角色状态")
    public void changeRoleStatus(String roleIdText, int status, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        long roleId = parseRequiredId(roleIdText);
        List<AdminRoleLockRow> rows = adminDataMapper.selectRoleForUpdate(roleId);
        if (rows.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ROLE_NOT_FOUND);
        }
        String code = rows.get(0).getCode();
        if (status == 0 && "SUPER_ADMIN".equals(code)) {
            long enabled = adminDataMapper.countEnabledSuperAdmins();
            if (enabled <= 1) {
                throw new BusinessException(AdminErrorCode.LAST_SUPER_ADMIN);
            }
        }
        adminDataMapper.updateRoleStatus(roleId, status, principal.getId());
        bumpRoleUsers(roleId);
    }

    /**
     * 覆盖角色权限并清理受影响账号旧会话
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.ROLE, targetIdField = "roleId",
            summary = "修改角色权限")
    public void saveRolePermissions(RolePermissionRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        long roleId = parseRequiredId(request.getRoleId());
        List<String> roleRows = adminDataMapper.selectRoleCodeForUpdate(roleId);
        if (roleRows.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ROLE_NOT_FOUND);
        }
        Set<Long> permissionIds = request.getPermissionIds().stream().map(this::parseRequiredId).collect(Collectors.toSet());
        if (!permissionIds.isEmpty() && adminDataMapper.countPermissions(permissionIds) != permissionIds.size()) {
            throw new BusinessException(AdminErrorCode.PERMISSION_NOT_FOUND);
        }
        if ("SUPER_ADMIN".equals(roleRows.get(0))) {
            throw new BusinessException(AdminErrorCode.BUILT_IN_SUPER_PERMISSION_PROTECTED);
        }
        adminDataMapper.deleteRolePermissions(roleId);
        for (Long permissionId : permissionIds) {
            adminDataMapper.insertRolePermission(IdGenerator.nextId(), roleId, permissionId, principal.getId());
        }
        bumpRoleUsers(roleId);
    }

    /**
     * 新增或编辑权限定义
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.PERMISSION, targetIdField = "id",
            summary = "保存后台权限")
    public void savePermission(PermissionSaveRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        Long permissionId = parseOptionalId(request.getId());
        String module = normalizeModule(request.getModule());
        if (permissionId == null) {
            long newPermissionId = IdGenerator.nextId();
            try {
                adminDataMapper.insertPermission(newPermissionId, request.getCode().trim(), request.getName().trim(), module,
                        StringUtils.hasText(request.getDescription()) ? request.getDescription().trim() : "", principal.getId());
            } catch (DuplicateKeyException exception) {
                throw new BusinessException(AdminErrorCode.PERMISSION_CODE_EXISTS);
            }
            Long superAdminRoleId = adminDataMapper.selectSuperAdminRoleIdForUpdate();
            if (superAdminRoleId == null) {
                throw new BusinessException(AdminErrorCode.ROLE_NOT_FOUND);
            }
            adminDataMapper.insertRolePermission(IdGenerator.nextId(), superAdminRoleId, newPermissionId, "SYSTEM");
            return;
        }
        List<AdminPermissionLockRow> found = adminDataMapper.selectPermissionForUpdate(permissionId);
        if (found.isEmpty()) {
            throw new BusinessException(AdminErrorCode.PERMISSION_NOT_FOUND);
        }
        if (!request.getCode().trim().equals(found.get(0).getCode())) {
            throw new BusinessException(AdminErrorCode.PERMISSION_IN_USE);
        }
        try {
            adminDataMapper.updatePermission(permissionId, request.getCode().trim(), request.getName().trim(), module,
                    StringUtils.hasText(request.getDescription()) ? request.getDescription().trim() : "", principal.getId());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(AdminErrorCode.PERMISSION_CODE_EXISTS);
        }
    }

    /**
     * 新增或编辑菜单定义，拒绝自环和不存在的父菜单
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.MENU, targetIdField = "id",
            summary = "保存后台菜单")
    public void saveMenu(MenuSaveRequest request, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        // 复用共享角色行作为菜单结构写锁，防止多个 Pod 同时调整父级形成循环
        adminDataMapper.selectSuperAdminRoleIdForUpdate();
        Long menuId = parseOptionalId(request.getId());
        long parentId = parseRequiredId(request.getParentId());
        String module = normalizeModule(request.getModule());
        List<AdminMenuRow> menuRows = adminDataMapper.selectAdminMenus();
        Map<Long, AdminMenuRow> menuIndex = new LinkedHashMap<>();
        for (AdminMenuRow menuRow : menuRows) {
            menuIndex.put(menuRow.getId(), menuRow);
        }
        Set<Long> visited = new HashSet<>();
        Long ancestorId = parentId;
        while (ancestorId != null && ancestorId != 0L) {
            AdminMenuRow ancestor = menuIndex.get(ancestorId);
            if (ancestor == null || ancestorId.equals(menuId) || !visited.add(ancestorId)
                    || AdminMenuTypeEnum.fromRoutePath(ancestor.getRoutePath()) != AdminMenuTypeEnum.DIRECTORY) {
                throw new BusinessException(AdminErrorCode.MENU_PARENT_INVALID);
            }
            ancestorId = ancestor.getParentId();
        }
        boolean directory = request.getMenuType() == AdminMenuTypeEnum.DIRECTORY;
        if (!directory && (!StringUtils.hasText(request.getRoutePath())
                || menuRows.stream().anyMatch(menuRow -> menuId != null && menuId.equals(menuRow.getParentId())))) {
            throw new BusinessException(AdminErrorCode.MENU_CONFIGURATION_INVALID);
        }
        String routePath = directory ? "" : request.getRoutePath().trim();
        String permissionCode = !directory && StringUtils.hasText(request.getPermissionCode()) ? request.getPermissionCode().trim() : "";
        if (StringUtils.hasText(permissionCode) && adminDataMapper.countPermissionCode(permissionCode) == 0) {
            throw new BusinessException(AdminErrorCode.PERMISSION_NOT_FOUND);
        }
        if (menuId == null) {
            try {
                adminDataMapper.insertMenu(IdGenerator.nextId(), parentId, request.getName().trim(), module, request.getRouteName().trim(),
                        routePath, permissionCode, request.getSortOrder(), request.getStatus(), principal.getId());
            } catch (DuplicateKeyException exception) {
                throw new BusinessException(AdminErrorCode.MENU_ROUTE_EXISTS);
            }
            return;
        }
        if (adminDataMapper.countMenu(menuId) == 0) {
            throw new BusinessException(AdminErrorCode.MENU_NOT_FOUND);
        }
        try {
            adminDataMapper.updateMenu(menuId, parentId, request.getName().trim(), module, request.getRouteName().trim(), routePath,
                    permissionCode, request.getSortOrder(), request.getStatus(), principal.getId());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(AdminErrorCode.MENU_ROUTE_EXISTS);
        }
    }

    /**
     * 修改菜单启用状态
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ADMIN, action = AdminAuditActionEnum.UPDATE, targetType = AdminAuditTargetEnum.MENU, targetIdField = "menuIdText",
            summary = "修改后台菜单状态")
    public void changeMenuStatus(String menuIdText, int status, SessionPrincipal principal) {
        requireSuperAdmin(principal);
        long menuId = parseRequiredId(menuIdText);
        if (adminDataMapper.countMenu(menuId) == 0) {
            throw new BusinessException(AdminErrorCode.MENU_NOT_FOUND);
        }
        adminDataMapper.updateMenuStatus(menuId, status, principal.getId());
    }

    /**
     * 要求当前会话属于启用的超级管理员角色
     */
    private void requireSuperAdmin(SessionPrincipal principal) {
        if (principal == null || !principal.getRoleCodes().contains("SUPER_ADMIN")) {
            throw new AccessDeniedException("super administrator required");
        }
    }

    private long parseRequiredId(String value) {
        try {
            return Long.parseLong(value);
        } catch (RuntimeException exception) {
            throw new BusinessException(AdminErrorCode.ROLE_NOT_FOUND);
        }
    }

    private Long parseOptionalId(String value) {
        return StringUtils.hasText(value) ? parseRequiredId(value) : null;
    }

    /**
     * 规范并校验业务模块编码
     */
    private String normalizeModule(String value) {
        String moduleCode = value == null ? "" : value.trim().toUpperCase();
        boolean valid = Arrays.stream(AdminModuleEnum.values())
                .anyMatch(item -> item.getCode().equals(moduleCode));
        if (!valid) {
            throw new BusinessException(AdminErrorCode.PERMISSION_NOT_FOUND);
        }
        return moduleCode;
    }

    private void bumpRoleUsers(long roleId) {
        List<String> userIds = adminDataMapper.selectRoleUserIds(roleId);
        bumpUserVersions(userIds, "SYSTEM");
        userIds.forEach(id -> sessionRevocationService.revoke("ADMIN", id));
    }

    /**
     * 先取得账号主键再逐条更新，避免 MySQL 1093 同表更新限制
     */
    private void bumpUserVersions(List<String> userIds, String updateBy) {
        for (String userId : userIds) {
            adminDataMapper.incrementRoleUserAuthVersion(userId, updateBy);
        }
    }
}
