package com.shiwu.mall.cart.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 更新购物车数量并校验编辑版本
 */
@Data
public class CartUpdateRequest {

    /**
     * 条目标识
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 目标数量
     */
    @NotNull(message = "请输入数量")
    @Min(value = 1, message = "数量不能小于1")
    @Max(value = 99, message = "数量不能大于99")
    private Integer quantity;

    /**
     * 编辑版本号
     */
    @NotNull(message = "请提供版本号")
    @Min(value = 0, message = "版本号不正确")
    private Integer version;

}
