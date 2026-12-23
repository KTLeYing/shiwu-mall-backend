package com.shiwu.mall.payment.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模拟支付尝试状态及统一中文标签
 */
@Getter
@RequiredArgsConstructor
public enum PaymentStatusEnum {

    SUCCESS("SUCCESS", "支付成功"),
    FAILED("FAILED", "支付失败");

    private final String code;

    private final String desc;
}
