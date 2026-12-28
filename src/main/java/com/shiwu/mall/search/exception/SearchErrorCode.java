package com.shiwu.mall.search.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 搜索模块独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum SearchErrorCode implements ErrorCode {

    INVALID_REQUEST(110000, "搜索参数无效"),
    MEMBER_NOT_FOUND(110001, "会员不存在"),
    HOT_NOT_FOUND(110002, "热门词不存在"),
    KEYWORD_EXISTS(110003, "热门词已存在"),
    VERSION_CONFLICT(110004, "热门词已被修改，请刷新后重试"),
    HOT_LIMIT(110005, "热门词最多保存一百条");

    private final int code;
    private final String message;
}
