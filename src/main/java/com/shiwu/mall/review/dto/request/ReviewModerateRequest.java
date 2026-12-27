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
 * 后台展示状态变更请求
 */
@Data
public class ReviewModerateRequest {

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
     * 目标展示状态
     */
    @NotNull
    @Pattern(regexp = "VISIBLE|HIDDEN", message = "评价状态无效")
    private String status;

    /**
     * 一至二百五十六字管理原因，不返回会员和公开端
     */
    @NotBlank(message = "管理原因不能为空")
    @Size(max = 256, message = "管理原因最多256字")
    private String reason;
}

