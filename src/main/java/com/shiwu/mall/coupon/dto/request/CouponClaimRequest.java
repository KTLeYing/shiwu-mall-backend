package com.shiwu.mall.coupon.dto.request;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/**
 * 会员领取优惠券请求
 */
@Data
public class CouponClaimRequest {

    /**
     * 模板标识，以字符串传递
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String templateId;
}
