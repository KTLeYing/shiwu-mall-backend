package com.shiwu.mall.order.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 整单复购的订单与会员范围幂等标识
 */
@Data
public class OrderRebuyRequest {

    /**
     * 原订单 ID，以字符串传递
     */
    @NotBlank
    @DecimalMax(value = "9223372036854775807", message = "订单标识超出范围")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "订单标识格式不正确")
    private String id;

    /**
     * 同一次复购重试共用的 UUID
     */
    @NotBlank
    @Size(max = 64)
    @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", message = "请求标识必须为UUID")
    private String requestKey;
}
