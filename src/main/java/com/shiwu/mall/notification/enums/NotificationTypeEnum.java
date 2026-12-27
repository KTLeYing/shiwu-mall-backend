package com.shiwu.mall.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 站内通知类型字典
 */
@Getter
@RequiredArgsConstructor
public enum NotificationTypeEnum {

    SHIPMENT("SHIPMENT", "订单发货"),
    REFUND_APPROVED("REFUND_APPROVED", "退款成功"),
    REFUND_REJECTED("REFUND_REJECTED", "退款未通过") ;

    private final String code;
    private final String desc;
}
