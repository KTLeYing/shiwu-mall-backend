package com.shiwu.mall.refund.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 独立售后状态，不改变主订单履约状态
 */
@Getter
@RequiredArgsConstructor
public enum RefundStatusEnum {

    PENDING("PENDING", "待审核"),
    REJECTED("REJECTED", "已拒绝"),
    REFUNDED("REFUNDED", "已退款");

    private final String code;

    private final String desc;
}
