package com.shiwu.mall.coupon.controller.admin;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.coupon.service.CouponService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.shiwu.mall.coupon.dto.request.CouponGrantRequest;
import com.shiwu.mall.coupon.dto.request.CouponQueryRequest;
import com.shiwu.mall.coupon.dto.request.CouponSaveRequest;
import com.shiwu.mall.coupon.dto.request.CouponStatusRequest;
import com.shiwu.mall.coupon.dto.vo.CouponPageVO;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 后台优惠券模板查询、创建、启停和指定会员发放
 */
@RestController
@RequestMapping("/api/admin/coupon")
@RequiredArgsConstructor
public class AdminCouponController {

    private final CouponService couponService;

    /**
     * 分页查询不可变规则模板
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('coupon:read')")
    public ApiResponse<CouponPageVO> page(@Valid CouponQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(couponService.page(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 创建优惠券模板并返回字符串标识
     */
    @PostMapping("/save")
    @PreAuthorize("hasAuthority('coupon:write')")
    public ApiResponse<String> save(@Valid @RequestBody CouponSaveRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(couponService.save(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 启用或停用优惠券模板
     */
    @PostMapping("/change-status")
    @PreAuthorize("hasAuthority('coupon:write')")
    public ApiResponse<Void> changeStatus(@Valid @RequestBody CouponStatusRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        couponService.changeStatus(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 向指定会员幂等发放唯一优惠券
     */
    @PostMapping("/grant")
    @PreAuthorize("hasAuthority('coupon:grant')")
    public ApiResponse<String> grant(@Valid @RequestBody CouponGrantRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(couponService.grant(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }
}
