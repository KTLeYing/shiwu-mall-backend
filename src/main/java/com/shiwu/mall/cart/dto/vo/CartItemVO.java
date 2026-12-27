package com.shiwu.mall.cart.dto.vo;

import lombok.Data;

/**
 * 返回购物车条目和商品当前状态
 */
@Data
public class CartItemVO {

    /**
     * 条目标识
     */
    private String id;

    /**
     * 商品标识
     */
    private String productId;

    /**
     * 规格标识
     */
    private String skuId;

    /**
     * 规格展示名称，订单返回下单时的快照
     */
    private String skuName;

    /**
     * 商品名称
     */
    private String name;

    /**
     * 商品简述
     */
    private String subtitle;

    /**
     * 封面地址
     */
    private String coverUrl;

    /**
     * 当前售价单位分
     */
    private Integer price;

    /**
     * 当前可用库存
     */
    private Integer stock;

    /**
     * 购买数量
     */
    private Integer quantity;

    /**
     * 是否选中
     */
    private Boolean selected;

    /**
     * 当前是否有效
     */
    private Boolean valid;

    /**
     * 失效原因
     */
    private String invalidReason;

    /**
     * 编辑版本号
     */
    private Integer version;

}
