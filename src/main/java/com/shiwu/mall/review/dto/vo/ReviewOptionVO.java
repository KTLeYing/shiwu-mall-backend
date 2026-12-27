package com.shiwu.mall.review.dto.vo;

import lombok.Data;

/**
 * 后端枚举评价状态选项
 */
@Data
public class ReviewOptionVO {

    /**
     * 状态编码
     */
    private String code;

    /**
     * 状态中文说明
     */
    private String desc;
}

