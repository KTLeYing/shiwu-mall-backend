package com.shiwu.mall.member.controller.h5;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.MemberEngagementQueryRequest;
import com.shiwu.mall.member.dto.request.MemberFavoriteRequest;
import com.shiwu.mall.member.dto.request.MemberProductRequest;
import com.shiwu.mall.member.dto.vo.MemberEngagementPageVO;
import com.shiwu.mall.member.dto.vo.MemberProductStateVO;
import com.shiwu.mall.member.service.MemberEngagementService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供仅从当前 H5 会话确定归属的会员商品收藏与最近浏览入口
 */
@RestController
@RequestMapping("/api/h5/member/product")
@RequiredArgsConstructor
public class H5MemberProductController {

    private final MemberEngagementService memberEngagementService;

    /**
     * 查询当前商品收藏状态
     */
    @GetMapping("/state/{productId}")
    public ApiResponse<MemberProductStateVO> state(@PathVariable String productId,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberEngagementService.state(principal.getId(), productId), RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等设置当前会员商品收藏目标状态
     */
    @PostMapping("/favorite")
    public ApiResponse<Void> favorite(@Valid @RequestBody MemberFavoriteRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberEngagementService.favorite(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 记录当前会员最近访问的公开商品
     */
    @PostMapping("/visit")
    public ApiResponse<Void> visit(@Valid @RequestBody MemberProductRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberEngagementService.visit(principal.getId(), input.getProductId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询当前会员收藏商品分页
     */
    @GetMapping("/favorites")
    public ApiResponse<MemberEngagementPageVO> favorites(@Valid MemberEngagementQueryRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberEngagementService.page(principal.getId(), input, false), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询当前会员最近浏览分页
     */
    @GetMapping("/history")
    public ApiResponse<MemberEngagementPageVO> history(@Valid MemberEngagementQueryRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberEngagementService.page(principal.getId(), input, true), RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等移除当前会员商品浏览记录
     */
    @PostMapping("/history/remove")
    public ApiResponse<Void> removeHistory(@Valid @RequestBody MemberProductRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberEngagementService.removeHistory(principal.getId(), input.getProductId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等清空当前会员浏览记录
     */
    @PostMapping("/history/clear")
    public ApiResponse<Void> clearHistory(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberEngagementService.clearHistory(principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
