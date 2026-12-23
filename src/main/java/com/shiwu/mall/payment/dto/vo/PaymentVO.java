package com.shiwu.mall.payment.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 单次模拟支付尝试的结果
 */
@Data
public class PaymentVO {

    /**
     * 支付记录 ID，以字符串返回
     */
    private String id;

    /**
     * 订单 ID，以字符串返回
     */
    private String orderId;

    /**
     * 支付状态 SUCCESS 或 FAILED
     */
    private String status;

    /**
     * 支付状态中文说明
     */
    private String statusDesc;

    /**
     * 订单应付金额，单位分
     */
    private Long amount;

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
}
