package com.shiwu.mall.coupon.dto.request;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/**
 * 模板分页查询请求
 */
@Data
public class CouponQueryRequest {

    /**
     * 页码，从一开始
     */
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页数量，最多一百
     */
    @Min(1)
    @Max(100)
    private Integer pageSize = 20;

    /**
     * 按名称查询
     */
    @Size(max = 128)
    private String keyword;

    /**
     * 状态，1启用0禁用
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
