package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 会员商品收藏目标状态
 */
@Data
public class MemberFavoriteRequest {

    /**
     * 商品 ID，以字符串传入
     */
    @NotBlank(message = "商品标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "商品标识无效")
    private String productId;

    /**
     * 期望收藏状态，重复设置保持幂等
     */
    @NotNull(message = "收藏状态不能为空")
    private Boolean favorited;
}
