package com.shiwu.mall.admin.auth;

import java.io.IOException;
import java.util.List;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.permission.AdminPermissionService;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.LoginFlow;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.security.dto.*;
import com.shiwu.mall.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 提供管理端登录身份和菜单接口
 */
@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {

    private final LoginFlow flow;

    private final AdminPermissionService permissions;

    /**
     * 注入会话流程和菜单读取服务
     */
    public AdminAuthController(LoginFlow flow, AdminPermissionService permissions) {
        this.flow = flow;
        this.permissions = permissions;
    }

    /**
     * 创建当前端匿名会话令牌
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfResponse> csrf(HttpServletRequest request) {
        return ApiResponse.success(flow.csrf(request), RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验凭证建立管理端身份
     */
    @PostMapping("/login")
    public ApiResponse<AdminMeResponse> login(@Valid @RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) throws IOException {
        SessionPrincipal principal = flow.login("ADMIN", input, request, response,
                AdminErrorCode.LOGIN_FAILED, AdminErrorCode.LOGIN_TOO_FREQUENT);
        return principal == null ? null : ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 退出当前管理端会话
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        flow.logout(request, response);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前管理员必要信息
     */
    @GetMapping("/me")
    public ApiResponse<AdminMeResponse> me(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前管理员可访问菜单
     */
    @GetMapping("/menus")
    public ApiResponse<List<MenuResponse>> menus(@AuthenticationPrincipal SessionPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.success(permissions.menus(principal.getPermissionCodes()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 将会话快照转换为公开身份数据
     */
    private AdminMeResponse meData(SessionPrincipal principal) {
        AdminMeResponse data = new AdminMeResponse();
        data.setId(principal.getId());
        data.setUsername(principal.getUsername());
        data.setDisplayName(principal.getDisplayName());
        data.setRoleCodes(principal.getRoleCodes());
        data.setPermissionCodes(principal.getPermissionCodes());
        return data;
    }
}
