package com.shiwu.mall.order.dto.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 订单导出专用投影，仅包含运营所需非敏感字段
 */
@Data
public class OrderExportRowVO {

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 履约状态代码
     */
    private String status;

    /**
     * 商品金额，单位分
     */
    private Long totalAmount;

    /**
     * 优惠金额，单位分
     */
    private Long discountAmount;

    /**
     * 运费金额，单位分
     */
    private Long shippingAmount;

    /**
     * 实付金额，单位分
     */
    private Long payAmount;

    /**
     * 物流公司
     */
    private String carrier;

    /**
     * 运单号
     */
    private String trackingNo;

    /**
     * 创建时间，UTC
     */
    private LocalDateTime createTime;

    /**
     * 更新时间，UTC
     */
    private LocalDateTime updateTime;
}
