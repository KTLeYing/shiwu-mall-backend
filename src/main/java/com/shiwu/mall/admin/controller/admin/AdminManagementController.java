package com.shiwu.mall.admin.controller.admin;

import java.util.List;

import com.shiwu.mall.admin.dto.request.ChangeStatusRequest;
import com.shiwu.mall.admin.dto.request.AssignAdminRolesRequest;
import com.shiwu.mall.admin.dto.request.AuditQueryRequest;
import com.shiwu.mall.admin.dto.request.CreateAdminRequest;
import com.shiwu.mall.admin.dto.request.MenuSaveRequest;
import com.shiwu.mall.admin.dto.request.PermissionSaveRequest;
import com.shiwu.mall.admin.dto.request.RolePermissionRequest;
import com.shiwu.mall.admin.dto.request.RoleSaveRequest;
import com.shiwu.mall.admin.dto.request.StatusRequest;
import com.shiwu.mall.admin.dto.vo.AdminMenuVO;
import com.shiwu.mall.admin.dto.vo.AuditLogPageVO;
import com.shiwu.mall.admin.dto.vo.PageVO;
import com.shiwu.mall.admin.dto.vo.PermissionVO;
import com.shiwu.mall.admin.dto.vo.RoleVO;
import com.shiwu.mall.admin.dto.vo.SummaryVO;
import com.shiwu.mall.admin.service.AdminManagementService;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.admin.audit.service.AdminAuditLogService;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 暴露按独立动作权限保护的管理接口
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminManagementController {

    private final AdminManagementService adminManagementService;

    private final AdminPermissionService adminPermissionService;

    private final AdminAuditLogService adminAuditLogService;

    /**
     * 读取本期管理工作台数据
     */
    @GetMapping("/workbench/summary")
    @PreAuthorize("hasAuthority('workbench:read')")
    public ApiResponse<SummaryVO> summary(HttpServletRequest request) {
        return ApiResponse.success(adminManagementService.summary(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按合法分页参数读取管理员列表
     */
    @GetMapping("/account/page")
    @PreAuthorize("hasAuthority('admin:user:read')")
    public ApiResponse<PageVO> page(@RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize, HttpServletRequest request) {
        return ApiResponse.success(adminManagementService.page(page, pageSize), RequestIdFilter.getRequestId(request));
    }

    /**
     * 执行账号启停与权限版本更新
     */
    @PostMapping("/account/change-status")
    @PreAuthorize("hasAuthority('admin:user:status')")
    public ApiResponse<Void> changeStatus(@Valid @RequestBody ChangeStatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminManagementService.changeStatus(principal.getId(), input.getUserId(), input.getStatus(), RequestIdFilter.getRequestId(request));
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 新增后台管理员账号，仅超级管理员可以操作
     */
    @PostMapping("/account/create")
    public ApiResponse<Void> createAccount(@Valid @RequestBody CreateAdminRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminManagementService.createAccount(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 覆盖后台管理员角色授权，仅超级管理员可以操作
     */
    @PostMapping("/account/roles")
    public ApiResponse<Void> assignRoles(@Valid @RequestBody AssignAdminRolesRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminManagementService.assignRoles(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 分页查询后台操作审计日志，仅超级管理员可以查看
     */
    @GetMapping("/audit/page")
    public ApiResponse<AuditLogPageVO> auditPage(@Valid AuditQueryRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(adminAuditLogService.page(input, principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询后台页面使用的公共枚举选项
     */
    /**
     * 只读查询角色及授予权限
     */
    @GetMapping("/role/list")
    public ApiResponse<List<RoleVO>> roles(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(adminPermissionService.list(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询完整权限编目
     */
    @GetMapping("/permission/list")
    public ApiResponse<?> permissions(@RequestParam(defaultValue = "false") boolean options,
            @AuthenticationPrincipal SessionPrincipal principal,
            HttpServletRequest request) {
        if (options) {
            return ApiResponse.success(adminPermissionService.options(principal), RequestIdFilter.getRequestId(request));
        }
        return ApiResponse.success(adminPermissionService.permissions(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询完整菜单编目
     */
    @GetMapping("/menu/list")
    public ApiResponse<List<AdminMenuVO>> adminMenus(@AuthenticationPrincipal SessionPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.success(adminPermissionService.adminMenus(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 新增或编辑角色，仅超级管理员可操作
     */
    @PostMapping("/role/save")
    public ApiResponse<Void> saveRole(@Valid @RequestBody RoleSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.saveRole(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 修改角色启用状态，仅超级管理员可操作
     */
    @PostMapping("/role/change-status")
    public ApiResponse<Void> changeRoleStatus(@Valid @RequestBody StatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.changeRoleStatus(input.getId(), input.getStatus(), principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 覆盖角色权限，仅超级管理员可操作
     */
    @PostMapping("/role/permissions")
    public ApiResponse<Void> saveRolePermissions(@Valid @RequestBody RolePermissionRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.saveRolePermissions(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 新增或编辑权限，仅超级管理员可操作
     */
    @PostMapping("/permission/save")
    public ApiResponse<Void> savePermission(@Valid @RequestBody PermissionSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.savePermission(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 新增或编辑菜单，仅超级管理员可操作
     */
    @PostMapping("/menu/save")
    public ApiResponse<Void> saveMenu(@Valid @RequestBody MenuSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.saveMenu(input, principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 修改菜单启用状态，仅超级管理员可操作
     */
    @PostMapping("/menu/change-status")
    public ApiResponse<Void> changeMenuStatus(@Valid @RequestBody StatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminPermissionService.changeMenuStatus(input.getId(), input.getStatus(), principal);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
