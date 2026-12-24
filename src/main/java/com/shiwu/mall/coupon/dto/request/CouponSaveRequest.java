package com.shiwu.mall.coupon.dto.request;

import lombok.Data;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/**
 * 创建规则不可变的满减模板
 */
@Data
public class CouponSaveRequest {

    /**
     * 优惠券名称
     */
    @NotBlank
    @Size(max = 128)
    private String name;

    /**
     * 满减门槛，整数分
     */
    @NotNull
    @Min(1)
    @Max(9007199254740991L)
    private Long thresholdAmount;

    /**
     * 减免金额，小于门槛的整数分
     */
    @NotNull
    @Min(1)
    @Max(9007199254740991L)
    private Long discountAmount;

    /**
     * 发放总量，最多一百万
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer totalCount;

    /**
     * 开始时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @NotNull
    private LocalDateTime startTime;

    /**
     * 结束时间，UTC，不含此刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @NotNull
    private LocalDateTime endTime;
}
