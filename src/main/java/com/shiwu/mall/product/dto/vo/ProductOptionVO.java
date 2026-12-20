package com.shiwu.mall.product.dto.vo;

import lombok.Data;

/**
 * 返回商品模块维护的枚举选项
 */
@Data
public class ProductOptionVO {

    /**
     * 大写枚举编码
     */
    private String code;

    /**
     * 中文描述
     */
    private String desc;
}
