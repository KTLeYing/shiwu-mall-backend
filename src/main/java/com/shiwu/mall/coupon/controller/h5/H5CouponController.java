package com.shiwu.mall.coupon.controller.h5;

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
import java.util.List;
import com.shiwu.mall.coupon.dto.request.CouponClaimRequest;
import com.shiwu.mall.coupon.dto.vo.CouponTemplateVO;
import com.shiwu.mall.coupon.dto.vo.MemberCouponVO;

/**
 * 认证会员查询和领取自有优惠券
 */
@RestController
@RequestMapping("/api/h5/coupon")
@RequiredArgsConstructor
public class H5CouponController {

    private final CouponService couponService;

    /**
     * 查询有效模板和当前会员领取标志
     */
    @GetMapping("/center")
    public ApiResponse<List<CouponTemplateVO>> center(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(couponService.center(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询当前会员券和实时有效状态
     */
    @GetMapping("/mine")
    public ApiResponse<List<MemberCouponVO>> mine(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(couponService.mine(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等领取模板对应唯一会员券
     */
    @PostMapping("/claim")
    public ApiResponse<String> claim(@Valid @RequestBody CouponClaimRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(couponService.claim(principal.getId(), input.getTemplateId()), RequestIdFilter.getRequestId(request));
    }
}
