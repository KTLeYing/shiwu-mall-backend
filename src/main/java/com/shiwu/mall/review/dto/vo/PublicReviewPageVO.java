package com.shiwu.mall.review.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 评价分页业务数据
 */
@Data
public class PublicReviewPageVO {

    /**
     * 当前页评价记录
     */
    private List<PublicReviewVO> records;

    /**
     * 匹配记录数
     */
    private long total;

    /**
     * 当前页码
     */
    private Integer page;

    /**
     * 每页记录数
     */
    private Integer pageSize;

    /**
     * 当前展示评价平均星数，空为零
     */
    private double averageRating;

    /**
     * 当前展示评价总数
     */
    private long reviewCount;
}

