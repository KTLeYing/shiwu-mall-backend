package com.shiwu.mall.admin.account;

import java.util.List;
import com.shiwu.mall.admin.permission.AdminPermissionService;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.security.dto.*;
import com.shiwu.mall.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 暴露按独立动作权限保护的管理接口
 */
@RestController
@RequestMapping("/api/admin")
public class AdminManagementController {

    private final AdminManagementService management;

    private final AdminPermissionService permissions;

    /**
     * 注入管理和权限只读服务
     */
    public AdminManagementController(AdminManagementService management, AdminPermissionService permissions) {
        this.management = management;
        this.permissions = permissions;
    }

    /**
     * 读取本期管理工作台数据
     */
    @GetMapping("/workbench/summary")
    @PreAuthorize("hasAuthority('workbench:read')")
    public ApiResponse<SummaryResponse> summary(HttpServletRequest request) {
        return ApiResponse.success(management.summary(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按合法分页参数读取管理员列表
     */
    @GetMapping("/account/page")
    @PreAuthorize("hasAuthority('admin:user:read')")
    public ApiResponse<PageResponse> page(@RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize, HttpServletRequest request) {
        return ApiResponse.success(management.page(page, pageSize), RequestIdFilter.getRequestId(request));
    }

    /**
     * 执行账号启停与权限版本更新
     */
    @PostMapping("/account/change-status")
    @PreAuthorize("hasAuthority('admin:user:status')")
    public ApiResponse<Void> changeStatus(@Valid @RequestBody ChangeStatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        management.changeStatus(principal.getId(), input.getUserId(), input.getStatus(), RequestIdFilter.getRequestId(request));
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 只读查询角色及授予权限
     */
    @GetMapping("/role/list")
    @PreAuthorize("hasAuthority('admin:role:read')")
    public ApiResponse<List<RoleResponse>> roles(HttpServletRequest request) {
        return ApiResponse.success(permissions.list(), RequestIdFilter.getRequestId(request));
    }
}
