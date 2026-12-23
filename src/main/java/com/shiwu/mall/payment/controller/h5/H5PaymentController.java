package com.shiwu.mall.payment.controller.h5;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.payment.dto.request.MockPaymentRequest;
import com.shiwu.mall.payment.dto.vo.PaymentConfigVO;
import com.shiwu.mall.payment.dto.vo.PaymentVO;
import com.shiwu.mall.payment.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 当前会员的模拟支付入口
 */
@RestController
@RequestMapping("/api/h5/payment")
@RequiredArgsConstructor
public class H5PaymentController {

    private final PaymentService paymentService;

    /**
     * 查询当前环境实际开放的支付能力
     */
    @GetMapping("/config")
    public ApiResponse<PaymentConfigVO> config(HttpServletRequest request) {
        return ApiResponse.success(paymentService.config(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 对当前会员订单模拟指定支付结果
     */
    @PostMapping("/mock")
    public ApiResponse<PaymentVO> mock(@Valid @RequestBody MockPaymentRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(paymentService.mock(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询自有订单最近支付结果
     */
    @GetMapping("/result/{orderId}")
    public ApiResponse<PaymentVO> result(@PathVariable String orderId,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(paymentService.result(principal.getId(), orderId), RequestIdFilter.getRequestId(request));
    }
}
