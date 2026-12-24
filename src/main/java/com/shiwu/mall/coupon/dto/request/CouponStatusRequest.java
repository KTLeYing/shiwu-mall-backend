package com.shiwu.mall.coupon.dto.request;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/**
 * 启停模板请求
 */
@Data
public class CouponStatusRequest {

    /**
     * 模板标识，以字符串传递
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String id;

    /**
     * 状态，1启用0禁用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;
}
