package com.shiwu.mall.member.auth;

import java.io.IOException;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.LoginFlow;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.security.dto.*;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.exception.MemberErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 提供会员注册登录及当前身份接口
 */
@RestController
@RequestMapping("/api/h5/auth")
public class MemberAuthController {

    private final LoginFlow flow;

    private final MemberAccountService accounts;

    /**
     * 注入会员注册与会话服务
     */
    public MemberAuthController(LoginFlow flow, MemberAccountService accounts) {
        this.flow = flow;
        this.accounts = accounts;
    }

    /**
     * 创建当前会员端匿名会话令牌
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfResponse> csrf(HttpServletRequest request) {
        return ApiResponse.success(flow.csrf(request), RequestIdFilter.getRequestId(request));
    }

    /**
     * 注册会员后等待用户主动登录
     */
    @PostMapping("/register")
    public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest input, HttpServletRequest request) {
        accounts.register(input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验会员凭证建立当前会话
     */
    @PostMapping("/login")
    public ApiResponse<MemberMeResponse> login(@Valid @RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) throws IOException {
        SessionPrincipal principal = flow.login("H5", input, request, response,
                MemberErrorCode.LOGIN_FAILED, MemberErrorCode.LOGIN_TOO_FREQUENT);
        return principal == null ? null : ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 只退出当前会员端会话
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        flow.logout(request, response);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前会员必要信息
     */
    @GetMapping("/me")
    public ApiResponse<MemberMeResponse> me(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 转换为不含内部版本的公开会员信息
     */
    private MemberMeResponse meData(SessionPrincipal principal) {
        MemberMeResponse data = new MemberMeResponse();
        data.setId(principal.getId());
        data.setUsername(principal.getUsername());
        data.setNickname(principal.getDisplayName());
        return data;
    }
}
