package com.shiwu.mall.refund.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 整单售后详情与操作历史
 */
@Data
public class RefundVO {

    /**
     * 售后标识，以字符串返回
     */
    private String id;

    /**
     * 订单标识，以字符串返回
     */
    private String orderId;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 会员标识，以字符串返回
     */
    private String memberId;

    /**
     * 原订单实付金额，整数分
     */
    private Long amount;

    /**
     * 状态，PENDING待审核、REJECTED已拒绝、REFUNDED已退款
     */
    private String status;

    /**
     * 状态中文说明
     */
    private String statusDesc;

    /**
     * 申请轮次，从零开始，仅重新申请时递增
     */
    private Integer version;

    /**
     * 申请原因
     */
    private String reason;

    /**
     * 最近一次审核说明
     */
    private String reviewReason;

    /**
     * 创建时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    /**
     * 最近一次审核时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewTime;

    /**
     * 申请和审核操作历史
     */
    private List<RefundOperationVO> operations = List.of();

}
