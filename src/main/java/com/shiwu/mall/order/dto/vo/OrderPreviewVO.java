package com.shiwu.mall.order.dto.vo;

import java.time.LocalDateTime;
import java.util.List;

import com.shiwu.mall.member.dto.vo.AddressVO;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * OrderPreviewVO业务数据
 */
@Data
public class OrderPreviewVO {

    /**
     * 试算商品
     */
    private List<OrderItemVO> items;

    /**
     * 自有收货地址
     */
    private AddressVO address;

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

}
