package com.shiwu.mall.product.dto.request;

import java.util.List;

import lombok.Data;

/**
 * 商品规格维度及其有序取值
 */
@Data
public class ProductSpecificationRequest {

    /**
     * 规格名称，归一化后最多 16 字
     */
    private String name;

    /**
     * 规格值，每维最多 10 个
     */
    private List<String> values;
}
