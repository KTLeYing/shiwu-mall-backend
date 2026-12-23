package com.shiwu.mall.payment.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模拟支付模块独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements ErrorCode {

    MOCK_DISABLED(64000, "当前环境未开放模拟支付"),
    INVALID_REQUEST(64001, "模拟支付参数无效"),
    ORDER_EXPIRED(64002, "订单支付已超时，请重新下单"),
    STATE_CONFLICT(64003, "当前订单状态不允许支付"),
    RECORD_CONFLICT(64004, "支付记录状态异常，请刷新后重试");

    private final int code;

    private final String message;
}
