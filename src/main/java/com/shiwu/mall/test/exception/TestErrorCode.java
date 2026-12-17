package com.shiwu.mall.test.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 维护 test 模块的独立业务错误码
 */
@Getter
@AllArgsConstructor
public enum TestErrorCode implements ErrorCode {

    RESOURCE_NOT_FOUND(20000, "测试资源不存在"),
    STATE_CONFLICT(20001, "测试资源状态不允许此操作");

    private final int code;

    private final String message;
}
