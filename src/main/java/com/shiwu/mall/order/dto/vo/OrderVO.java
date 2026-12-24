package com.shiwu.mall.order.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderVO业务数据
 */
@Data
public class OrderVO {

    /**
     * 记录标识，以字符串返回
     */
    private String id;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 会员标识，以字符串返回
     */
    private String memberId;

    /**
     * 订单或预占状态编码
     */
    private String status;

    /**
     * 订单状态中文说明
     */
    private String statusDesc;

    /**
     * 独立售后状态，无售后时为空
     */
    private String refundStatus;

    /**
     * 独立售后状态中文说明，无售后时为空
     */
    private String refundStatusDesc;

    /**
     * 收货人姓名快照
     */
    private String recipient;

    /**
     * 收货手机号码快照
     */
    private String phone;

    /**
     * 省市区与详细收货地址快照
     */
    private String addressText;

    /**
     * 会员订单备注
     */
    private String remark;

    /**
     * 物流承运商名称
     */
    private String carrier;

    /**
     * 物流运单编号
     */
    private String trackingNo;

    /**
     * 会员结算请求幂等键
     */
    @JsonIgnore
    private String requestKey;

    /**
     * 结算请求规范摘要
     */
    @JsonIgnore
    private String requestFingerprint;

    /**
     * 商品总金额，单位分
     */
    private Long totalAmount;

    /**
     * 运费金额，单位分
     */
    private Long shippingAmount;

    /**
     * 应付金额，单位分
     */
    private Long payAmount;

    /**
     * 优惠金额快照，整数分，无券为零
     */
    private Long discountAmount = 0L;

    /**
     * 优惠券名称快照，无券为空字符串
     */
    private String couponName = "";

    /**
     * 会员优惠券标识，以字符串返回，无券为空字符串
     */
    private String couponId = "";

    /**
     * 订单待支付到期时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresTime;

    /**
     * 订单支付时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidTime;

    /**
     * 订单发货时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime shippedTime;

    /**
     * 会员确认收货时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime receivedTime;

    /**
     * 创建时间，数据库UTC时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间，数据库UTC时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    /**
     * 商品快照
     */
    private List<OrderItemVO> items = List.of();

    /**
     * 操作历史
     */
    private List<OrderOperationVO> operations = List.of();

}
