package com.shiwu.mall.product.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护商品上下架状态编码与中文名称
 */
@Getter
@RequiredArgsConstructor
public enum ProductStatusEnum {

    ON_SALE("ON_SALE", "已上架"),
    OFF_SALE("OFF_SALE", "已下架");

    private final String code;

    private final String desc;
}
