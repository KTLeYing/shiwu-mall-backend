package com.shiwu.mall.order.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发货所需的订单和物流信息
 */
@Data
public class OrderShipRequest {

    /**
     * 订单 ID
     */
    @NotBlank(message = "订单不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "订单标识无效")
    private String id;

    /**
     * 物流公司名称，最多 64 字符
     */
    @NotBlank(message = "物流公司不能为空")
    @Size(max = 64, message = "物流公司最多64字符")
    private String carrier;

    /**
     * 运单号，最多 128 字符
     */
    @NotBlank(message = "运单号不能为空")
    @Size(max = 128, message = "运单号最多128字符")
    private String trackingNo;
}
