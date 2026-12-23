package com.shiwu.mall.cart.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 添加当前会员购物车商品
 */
@Data
public class CartAddRequest {

    /**
     * 规格标识
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String skuId;

    /**
     * 新增数量
     */
    @NotNull(message = "请输入数量")
    @Min(value = 1, message = "数量不能小于1")
    @Max(value = 99, message = "数量不能大于99")
    private Integer quantity;

}
