package com.shiwu.mall.review.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 商品评价展示状态
 */
@Getter
@RequiredArgsConstructor
public enum ReviewStatusEnum {

    VISIBLE("VISIBLE", "已展示"),
    HIDDEN("HIDDEN", "已隐藏");

    private final String code;

    private final String desc;
}
