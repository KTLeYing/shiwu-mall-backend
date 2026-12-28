package com.shiwu.mall.operations.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 专题启停状态
 */
@Getter
@RequiredArgsConstructor
public enum TopicStatusEnum {

    ENABLED("ENABLED", "启用", 1),
    DISABLED("DISABLED", "禁用", 0);

    private final String code;
    private final String desc;
    private final int value;
}

