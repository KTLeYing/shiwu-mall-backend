package com.shiwu.mall.product.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 批量操作中的单个商品及版本
 */
@Data
public class ProductBatchItemRequest {

    /**
     * 商品标识
     */
    @NotNull
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String id;

    /**
     * 列表读取时的商品版本
     */
    @NotNull
    @Min(0)
    private Integer version;
}
