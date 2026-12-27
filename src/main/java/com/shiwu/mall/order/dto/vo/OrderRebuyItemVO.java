package com.shiwu.mall.order.dto.vo;

import lombok.Data;

/**
 * 原订单单个规格的加购结果
 */
@Data
public class OrderRebuyItemVO {

    /**
     * 原订单规格 ID，以字符串返回
     */
    private String skuId;

    /**
     * 原订单商品名称快照
     */
    private String name;

    /**
     * 本次尝试加购的原订单数量
     */
    private Integer quantity;

    /**
     * 零表示成功，非零为该项业务错误码
     */
    private int code;

    /**
     * 该项处理结果中文提示
     */
    private String message;
}
