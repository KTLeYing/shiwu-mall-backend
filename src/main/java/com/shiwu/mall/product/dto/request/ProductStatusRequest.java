package com.shiwu.mall.product.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 修改商品上下架状态并检查编辑版本
 */
@Data
public class ProductStatusRequest {

    /**
     * 商品标识
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 目标状态编码
     */
    @NotBlank
    @Pattern(regexp = "ON_SALE|OFF_SALE")
    private String status;

    /**
     * 编辑版本号，修改时用于检测并发冲突
     */
    @NotNull
    @Min(0)
    private Integer version = 0;
}
