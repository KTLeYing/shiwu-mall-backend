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
 * 后台评价回复请求
 */
@Data
public class ReviewReplyRequest {

    /**
     * 评价标识，以字符串传入
     */
    @NotBlank(message = "标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式无效")
    private String id;

    /**
     * 修改版本
     */
    @NotNull(message = "版本不能为空")
    @Min(value = 0, message = "版本不能为负数")
    @JsonDeserialize(using = ReviewIntegerDeserializer.class)
    private Integer version;

    /**
     * 一至一千字纯文本回复
     */
    @NotBlank(message = "回复不能为空")
    @Size(max = 1000, message = "回复最多1000字")
    private String reply;
}

