package com.shiwu.mall.product.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回商品规格维度定义
 */
@Data
public class ProductSpecificationVO {

    /**
     * 规格维度名称
     */
    private String name;

    /**
     * 可选规格值
     */
    private List<String> values;
}
