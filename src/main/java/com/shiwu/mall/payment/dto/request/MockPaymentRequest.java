package com.shiwu.mall.payment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 仅携带订单和模拟结果，金额由服务端订单快照决定
 */
@Data
public class MockPaymentRequest {

    /**
     * 当前会员订单 ID
     */
    @NotNull(message = "订单不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "订单标识无效")
    private String orderId;

    /**
     * 是否模拟成功，必须明确指定
     */
    @NotNull(message = "模拟支付结果不能为空")
    private Boolean success;
}
