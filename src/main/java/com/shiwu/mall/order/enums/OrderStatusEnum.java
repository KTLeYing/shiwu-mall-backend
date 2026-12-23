package com.shiwu.mall.order.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 订单生命周期状态
 */
@Getter
@RequiredArgsConstructor
public enum OrderStatusEnum {

    PENDING_PAYMENT("PENDING_PAYMENT", "待支付"),
    PENDING_SHIPMENT("PENDING_SHIPMENT", "待发货"),
    SHIPPED("SHIPPED", "待收货"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消"),
    CLOSED("CLOSED", "超时关闭");

    private final String code;

    private final String desc;
}
