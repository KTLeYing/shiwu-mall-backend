package com.shiwu.mall.review.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 提交本人已完成订单的单条明细评价
 */
@Data
public class ReviewSubmitRequest {

    /**
     * 订单明细标识，以字符串传入
     */
    @NotBlank(message = "标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式无效")
    private String orderItemId;

    /**
     * 一至五星整数评分
     */
    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分至少一星")
    @Max(value = 5, message = "评分最多五星")
    @JsonDeserialize(using = ReviewIntegerDeserializer.class)
    private Integer rating;

    /**
     * 一至一千字纯文本评价
     */
    @NotBlank(message = "评价不能为空")
    @Size(max = 1000, message = "评价最多1000字")
    private String content;
}

