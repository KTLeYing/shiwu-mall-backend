package com.shiwu.mall.operations.dto.vo;

import java.util.List;

import com.shiwu.mall.product.dto.vo.ProductVO;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 公开专题及当前可售商品
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TopicDetailVO extends TopicSummaryVO {

    /**
     * 最多五十件按配置顺序排列的当前可售商品
     */
    private List<ProductVO> products;
}

