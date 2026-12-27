package com.shiwu.mall.product.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 批量修改商品状态，每个商品携带独立版本
 */
@Data
public class ProductBatchStatusRequest {

    /**
     * 待操作商品，每次最多一百项
     */
    @NotNull
    @Size(min = 1, max = 100)
    private List<@NotNull @Valid ProductBatchItemRequest> items;

    /**
     * 所有商品的目标状态
     */
    @NotNull
    @Pattern(regexp = "ON_SALE|OFF_SALE")
    private String status;
}
