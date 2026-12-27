package com.shiwu.mall.review.controller.admin;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.review.dto.request.ReviewModerateRequest;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewReplyRequest;
import com.shiwu.mall.review.dto.vo.AdminReviewPageVO;
import com.shiwu.mall.review.dto.vo.ReviewOptionVO;
import com.shiwu.mall.review.service.AdminReviewService;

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
 * 后台评价查询回复及展示管理协议入口
 */
@RestController
@RequestMapping("/api/admin/review")
@RequiredArgsConstructor
public class AdminReviewController {

    private final AdminReviewService adminReviewService;

    /**
     * 按商品或评价正文查询
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('review:read')")
    public ApiResponse<AdminReviewPageVO> page(@Valid ReviewQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(adminReviewService.page(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询评价状态枚举
     */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('review:read')")
    public ApiResponse<List<ReviewOptionVO>> options(HttpServletRequest request) {
        return ApiResponse.success(adminReviewService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 版本校验调整展示状态
     */
    @PostMapping("/moderate")
    @PreAuthorize("hasAuthority('review:moderate')")
    public ApiResponse<Void> moderate(@Valid @RequestBody ReviewModerateRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminReviewService.moderate(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 版本校验回复纯文本评价
     */
    @PostMapping("/reply")
    @PreAuthorize("hasAuthority('review:reply')")
    public ApiResponse<Void> reply(@Valid @RequestBody ReviewReplyRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminReviewService.reply(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
