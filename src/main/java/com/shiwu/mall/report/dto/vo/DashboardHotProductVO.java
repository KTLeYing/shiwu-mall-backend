package com.shiwu.mall.report.dto.vo;

import lombok.Data;

/**
 * 按已支付订单快照累计的热销商品
 */
@Data
public class DashboardHotProductVO {

    /**
     * 商品 ID，以字符串返回
     */
    private String productId;

    /**
     * 历史订单中的商品名称快照
     */
    private String name;

    /**
     * 已付款订单中商品数量之和
     */
    private long quantity;

    /**
     * 已付款商品明细金额之和，整数分
     */
    private long amount;
}
