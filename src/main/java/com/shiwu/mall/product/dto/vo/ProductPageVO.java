package com.shiwu.mall.product.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回商品分页查询结果
 */
@Data
public class ProductPageVO {

    /**
     * 当前页商品记录
     */
    private List<ProductVO> records;

    /**
     * 总记录数
     */
    private long total;

    /**
     * 当前页码
     */
    private int page;

    /**
     * 每页条数
     */
    private int pageSize;
}
