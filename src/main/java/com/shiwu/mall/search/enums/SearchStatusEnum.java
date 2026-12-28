package com.shiwu.mall.search.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 统一维护热门词启停状态
 */
@Getter
@RequiredArgsConstructor
public enum SearchStatusEnum {

    ENABLED("ENABLED", "启用", 1),
    DISABLED("DISABLED", "停用", 0);

    private final String code;
    private final String desc;
    private final int value;
}
