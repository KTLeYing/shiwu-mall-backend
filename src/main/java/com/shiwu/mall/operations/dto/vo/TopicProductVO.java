package com.shiwu.mall.operations.dto.vo;

import lombok.Data;

/**
 * 专题编辑商品选项
 */
@Data
public class TopicProductVO {

    /**
     * 商品ID
     */
    private String id;

    /**
     * 商品名称，删除时保留占位
     */
    private String name;

}

