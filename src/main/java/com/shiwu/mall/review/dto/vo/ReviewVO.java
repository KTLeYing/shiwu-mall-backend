package com.shiwu.mall.review.dto.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 本人历史评价，不包含管理原因
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ReviewVO extends PublicReviewVO {

    /**
     * 本人订单标识，以字符串返回
     */
    private String orderId;

    /**
     * 本人订单明细标识，以字符串返回
     */
    private String orderItemId;

    /**
     * 展示状态
     */
    private String status;

    /**
     * 展示状态中文说明
     */
    private String statusDesc;

    /**
     * 并发修改版本
     */
    private Integer version;
}

