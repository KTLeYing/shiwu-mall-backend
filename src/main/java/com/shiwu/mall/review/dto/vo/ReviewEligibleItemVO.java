package com.shiwu.mall.review.dto.vo;

import lombok.Data;

/**
 * 本人已完成订单的评价资格
 */
@Data
public class ReviewEligibleItemVO {

    /**
     * 订单明细标识，以字符串返回
     */
    private String orderItemId;

    /**
     * 商品标识，以字符串返回
     */
    private String productId;

    /**
     * 商品名称快照
     */
    private String name;

    /**
     * 购买规格名称快照
     */
    private String skuName;

    /**
     * 按订单归属授权的历史封面地址
     */
    private String coverUrl;

    /**
     * 该明细是否已评价
     */
    private boolean reviewed;
}

