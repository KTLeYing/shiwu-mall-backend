package com.shiwu.mall.coupon.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 优惠券独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum CouponErrorCode implements ErrorCode {
    INVALID_REQUEST(66000, "优惠券参数无效"),
    NOT_FOUND(66001, "优惠券不存在或不属于当前会员"),
    UNAVAILABLE(66002, "优惠券尚未生效、已过期或已停用"),
    SOLD_OUT(66003, "优惠券已领完"),
    THRESHOLD_NOT_MET(66004, "商品金额未达到优惠券门槛"),
    STATE_CONFLICT(66005, "优惠券状态已变化，请刷新后重试"),
    MEMBER_NOT_FOUND(66006, "会员不存在");

    private final int code;
    private final String message;
}
