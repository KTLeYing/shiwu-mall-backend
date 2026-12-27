package com.shiwu.mall.review.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 商品评价独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum ReviewErrorCode implements ErrorCode {

    INVALID_REQUEST(67000, "评价参数无效"),
    ORDER_NOT_FOUND(67001, "订单或订单明细不存在"),
    ORDER_NOT_COMPLETED(67002, "仅已完成订单可以评价"),
    REQUEST_CONFLICT(67003, "该订单明细已评价，不能提交不同内容"),
    NOT_FOUND(67004, "评价不存在"),
    VERSION_CONFLICT(67005, "评价已被其他人修改，请刷新后重试");

    private final int code;

    private final String message;
}
