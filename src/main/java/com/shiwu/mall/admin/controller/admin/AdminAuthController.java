package com.shiwu.mall.admin.controller.admin;

import java.io.IOException;
import java.util.List;

import com.shiwu.mall.admin.dto.vo.AdminMeVO;
import com.shiwu.mall.admin.dto.vo.MenuVO;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.dto.request.LoginRequest;
import com.shiwu.mall.common.dto.vo.CsrfVO;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.LoginFlow;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 提供管理端登录身份和菜单接口
 */
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final LoginFlow loginFlow;

    private final AdminPermissionService adminPermissionService;

    /**
     * 创建当前端匿名会话令牌
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfVO> csrf(HttpServletRequest request) {
        return ApiResponse.success(loginFlow.csrf(request), RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验凭证建立管理端身份
     */
    @PostMapping("/login")
    public ApiResponse<AdminMeVO> login(@Valid @RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) throws IOException {
        SessionPrincipal principal = loginFlow.login("ADMIN", input, request, response,
                AdminErrorCode.LOGIN_FAILED, AdminErrorCode.LOGIN_TOO_FREQUENT);
        return principal == null ? null : ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 退出当前管理端会话
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        loginFlow.logout(request, response);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前管理员必要信息
     */
    @GetMapping("/me")
    public ApiResponse<AdminMeVO> me(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前管理员可访问菜单
     */
    @GetMapping("/menus")
    public ApiResponse<List<MenuVO>> menus(@AuthenticationPrincipal SessionPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.success(adminPermissionService.menus(principal.getPermissionCodes()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 将会话快照转换为公开身份数据
     */
    private AdminMeVO meData(SessionPrincipal principal) {
        AdminMeVO adminMeVO = new AdminMeVO();
        adminMeVO.setId(principal.getId());
        adminMeVO.setUsername(principal.getUsername());
        adminMeVO.setDisplayName(principal.getDisplayName());
        adminMeVO.setRoleCodes(principal.getRoleCodes());
        adminMeVO.setPermissionCodes(principal.getPermissionCodes());
        return adminMeVO;
    }
}
