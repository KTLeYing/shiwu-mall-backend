package com.shiwu.mall.inventory.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 保存规格库存预警配置
 */
@Data
public class InventoryWarningRequest {

    /**
     * 规格标识
     */
    @NotNull
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String skuId;

    /**
     * 可用库存预警阈值
     */
    @NotNull
    @Min(0)
    @Max(1000000000)
    private Integer threshold;

    /**
     * 是否启用预警
     */
    @NotNull
    private Boolean enabled;

    /**
     * 当前配置版本，未配置时为 0
     */
    @NotNull
    @Min(0)
    private Integer version;
}
