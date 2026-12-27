package com.shiwu.mall.member.controller.h5;

import java.io.IOException;

import com.shiwu.mall.common.dto.request.LoginRequest;
import com.shiwu.mall.common.dto.vo.CsrfVO;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.LoginFlow;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.RegisterRequest;
import com.shiwu.mall.member.dto.vo.MemberMeVO;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.service.MemberAccountService;
import com.shiwu.mall.member.service.MemberProfileService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供会员注册登录及当前身份接口
 */
@RestController
@RequestMapping("/api/h5/auth")
@RequiredArgsConstructor
public class H5MemberAuthController {

    private final LoginFlow loginFlow;

    private final MemberAccountService memberAccountService;

    private final MemberProfileService memberProfileService;

    /**
     * 创建当前会员端匿名会话令牌
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfVO> csrf(HttpServletRequest request) {
        return ApiResponse.success(loginFlow.csrf(request), RequestIdFilter.getRequestId(request));
    }

    /**
     * 注册会员后等待用户主动登录
     */
    @PostMapping("/register")
    public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest input, HttpServletRequest request) {
        memberAccountService.register(input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验会员凭证建立当前会话
     */
    @PostMapping("/login")
    public ApiResponse<MemberMeVO> login(@Valid @RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) throws IOException {
        SessionPrincipal principal = loginFlow.login("H5", input, request, response,
                MemberErrorCode.LOGIN_FAILED, MemberErrorCode.LOGIN_TOO_FREQUENT);
        return principal == null ? null : ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 只退出当前会员端会话
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        loginFlow.logout(request, response);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回当前会员必要信息
     */
    @GetMapping("/me")
    public ApiResponse<MemberMeVO> me(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(meData(principal), RequestIdFilter.getRequestId(request));
    }

    /**
     * 读取数据库当前资料而非会话中的登录昵称快照
     */
    private MemberMeVO meData(SessionPrincipal principal) {
        return memberProfileService.getCurrent(principal.getId());
    }
}
