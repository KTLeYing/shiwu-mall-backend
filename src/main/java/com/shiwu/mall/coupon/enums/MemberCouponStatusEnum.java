package com.shiwu.mall.coupon.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 会员券持久化与展示状态
 */
@Getter
@RequiredArgsConstructor
public enum MemberCouponStatusEnum {
    AVAILABLE("AVAILABLE", "可使用"),
    LOCKED("LOCKED", "已锁定"),
    USED("USED", "已使用"),
    EXPIRED("EXPIRED", "已过期"),
    DISABLED("DISABLED", "已停用"),
    NOT_STARTED("NOT_STARTED", "未生效");

    private final String code;
    private final String desc;
}
