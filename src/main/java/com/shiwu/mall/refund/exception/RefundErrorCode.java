package com.shiwu.mall.refund.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 基础整单售后独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum RefundErrorCode implements ErrorCode {

    INVALID_REQUEST(65000, "退款参数无效"),
    NOT_FOUND(65001, "售后单不存在"),
    STATE_CONFLICT(65002, "当前订单或售后状态不允许此操作"),
    REQUEST_CONFLICT(65003, "售后申请内容冲突，请刷新后重试"),
    REVIEW_CONFLICT(65004, "售后单已审核，请勿提交不同审核结果"),
    MOCK_DISABLED(65005, "当前环境未开放模拟退款"),
    SHIPMENT_BLOCKED(65006, "订单售后处理中或已退款，不能发货");

    private final int code;

    private final String message;
}
