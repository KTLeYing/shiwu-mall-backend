package com.shiwu.mall.admin.controller.admin;

import java.util.List;

import com.shiwu.mall.admin.dto.request.ChangeStatusRequest;
import com.shiwu.mall.admin.dto.vo.PageVO;
import com.shiwu.mall.admin.dto.vo.RoleVO;
import com.shiwu.mall.admin.dto.vo.SummaryVO;
import com.shiwu.mall.admin.service.AdminManagementService;
import com.shiwu.mall.admin.service.AdminPermissionService;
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
     * 只读查询角色及授予权限
     */
    @GetMapping("/role/list")
    @PreAuthorize("hasAuthority('admin:role:read')")
    public ApiResponse<List<RoleVO>> roles(HttpServletRequest request) {
        return ApiResponse.success(adminPermissionService.list(), RequestIdFilter.getRequestId(request));
    }
}
