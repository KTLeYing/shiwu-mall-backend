package com.shiwu.mall.product.dto.request;

import java.util.List;

import lombok.Data;

/**
 * 保存一个组合的售价、可用库存和启用状态
 */
@Data
public class ProductSkuRequest {

    /**
     * 已有规格标识，新增组合为空
     */
    private String id;

    /**
     * 按规格维度顺序排列的组合值
     */
    private List<String> specValues;

    /**
     * 售价，单位分
     */
    private Integer price;

    /**
     * 可用库存，不含订单预占
     */
    private Integer stock;

    /**
     * 状态，1：启用，0：停用
     */
    private Integer status = 1;
}
