package com.shiwu.mall.refund.controller.h5;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.refund.dto.request.*;
import com.shiwu.mall.refund.dto.vo.*;
import com.shiwu.mall.refund.service.RefundService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 会员申请与查询自有订单售后
 */
@RestController
@RequestMapping("/api/h5/refund")
@RequiredArgsConstructor
public class H5RefundController {

    private final RefundService refundService;

    /**
     * 申请当前会员订单整单退款
     */
    @PostMapping("/apply")
    public ApiResponse<String> apply(@Valid @RequestBody RefundApplyRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(refundService.apply(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询当前会员订单的售后，尚未申请时返回空
     */
    @GetMapping("/order/{orderId}")
    public ApiResponse<RefundVO> byOrder(@PathVariable String orderId, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(refundService.byOrder(principal.getId(), orderId), RequestIdFilter.getRequestId(request));
    }
}
