package com.shiwu.mall.operations.dto.vo;

import lombok.Data;

/**
 * 公开专题摘要
 */
@Data
public class TopicSummaryVO {

    /**
     * 专题ID，以字符串传输
     */
    private String id;

    /**
     * 标题，最多64字
     */
    private String title;

    /**
     * 简介，最多512字
     */
    private String description;

    /**
     * 当前有效专题封面地址
     */
    private String imageUrl;

}

