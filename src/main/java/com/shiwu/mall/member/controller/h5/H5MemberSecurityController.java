package com.shiwu.mall.member.controller.h5;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.EmailCodeSendRequest;
import com.shiwu.mall.member.dto.request.EmailCodeVerifyRequest;
import com.shiwu.mall.member.dto.request.PasswordChangeRequest;
import com.shiwu.mall.member.dto.request.PasswordResetRequest;
import com.shiwu.mall.member.dto.request.PasswordResetSendRequest;
import com.shiwu.mall.member.dto.vo.SecuritySummaryVO;
import com.shiwu.mall.member.service.MemberSecurityService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供会员本人账号安全及匿名密码找回入口
 */
@RestController
@RequestMapping("/api/h5/member/security")
@RequiredArgsConstructor
public class H5MemberSecurityController {

    private final MemberSecurityService memberSecurityService;

    /**
     * 返回本人最新安全摘要
     */
    @GetMapping("/summary")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<SecuritySummaryVO> summary(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberSecurityService.summary(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验当前密码后向联系邮箱发送验证码
     */
    @PostMapping("/email/send")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> sendEmail(@AuthenticationPrincipal SessionPrincipal principal,
            @Valid @RequestBody EmailCodeSendRequest input, HttpServletRequest request) {
        memberSecurityService.sendEmail(principal.getId(), input, request.getRemoteAddr());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 原子消费验证码并绑定当前联系邮箱
     */
    @PostMapping("/email/verify")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> verifyEmail(@AuthenticationPrincipal SessionPrincipal principal,
            @Valid @RequestBody EmailCodeVerifyRequest input, HttpServletRequest request) {
        memberSecurityService.verifyEmail(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 校验旧密码后修改密码并失效全部旧会话
     */
    @PostMapping("/password/change")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal SessionPrincipal principal,
            @Valid @RequestBody PasswordChangeRequest input, HttpServletRequest request) {
        memberSecurityService.changePassword(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 对账号与已验证邮箱匹配请求发送短码，其他请求统一返回
     */
    @PostMapping("/password/reset/send")
    @PreAuthorize("permitAll()")
    public ApiResponse<Void> sendReset(@Valid @RequestBody PasswordResetSendRequest input, HttpServletRequest request) {
        memberSecurityService.sendReset(input, request.getRemoteAddr());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 使用账号、已验证邮箱与单次短码重置密码
     */
    @PostMapping("/password/reset")
    @PreAuthorize("permitAll()")
    public ApiResponse<Void> reset(@Valid @RequestBody PasswordResetRequest input, HttpServletRequest request) {
        memberSecurityService.resetPassword(input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
