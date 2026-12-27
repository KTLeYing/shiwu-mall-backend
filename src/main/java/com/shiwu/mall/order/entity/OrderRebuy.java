package com.shiwu.mall.order.entity;

import lombok.Data;

/**
 * 会员复购幂等结果持久化投影
 */
@Data
public class OrderRebuy {

    /**
     * 原订单 ID，以字符串读取
     */
    private String orderId;

    /**
     * 首次复购逐项结果的 JSON
     */
    private String resultJson;
}
