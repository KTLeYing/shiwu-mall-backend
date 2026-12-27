package com.shiwu.mall.review.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 评价分页和后台筛选条件
 */
@Data
public class ReviewQueryRequest {

    /**
     * 页码，从一开始
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页条数，上限一百
     */
    @NotNull
    @Min(1)
    @Max(100)
    private Integer pageSize = 10;

    /**
     * 后台商品名称或评价正文关键字
     */
    @Size(max = 128, message = "关键字最多128字")
    private String keyword;

    /**
     * 后台展示状态
     */
    @Pattern(regexp = "VISIBLE|HIDDEN|", message = "评价状态无效")
    private String status;
}

