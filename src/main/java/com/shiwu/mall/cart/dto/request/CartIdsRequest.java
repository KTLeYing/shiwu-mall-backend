package com.shiwu.mall.cart.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
import java.util.List;
/**
 * 选择需要操作的购物车条目
 */
@Data
public class CartIdsRequest {

    /**
     * 条目标识列表
     */
    @NotEmpty(message = "请选择购物车商品")
    @Size(max = 100, message = "最多选择100项")
    private List<@NotBlank(message = "标识不能为空") @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确") String> ids;

}
