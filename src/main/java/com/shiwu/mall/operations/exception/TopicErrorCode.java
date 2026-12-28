package com.shiwu.mall.operations.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 首页专题独立错误码
 */
@Getter
@RequiredArgsConstructor
public enum TopicErrorCode implements ErrorCode {

    INVALID_REQUEST(120000, "专题参数无效"),
    TOPIC_NOT_FOUND(120001, "专题不存在或当前不可用"),
    VERSION_CONFLICT(120002, "专题已被修改，请刷新后重试"),
    TOPIC_LIMIT(120003, "专题最多保存一百条"),
    IMAGE_NOT_FOUND(120004, "专题封面不存在"),
    PRODUCT_NOT_FOUND(120005, "所选商品已删除，请移除后重试");

    private final int code;
    private final String message;
}

