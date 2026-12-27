package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 会员商品标识请求，不接受会员标识
 */
@Data
public class MemberProductRequest {

    /**
     * 商品 ID，以字符串传入
     */
    @NotBlank(message = "商品标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "商品标识无效")
    private String productId;
}
