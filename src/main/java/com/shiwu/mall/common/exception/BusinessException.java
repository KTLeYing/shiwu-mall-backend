package com.shiwu.mall.common.exception;

import java.util.Objects;

import lombok.Getter;

/**
 * 承载模块错误码的通用业务异常
 */
@Getter
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    /**
     * 使用模块错误码创建业务异常
     */
    public BusinessException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "错误码不能为空").getMessage());
        if (errorCode.getCode() == 0) {
            throw new IllegalArgumentException("业务异常不能使用成功码");
        }
        this.errorCode = errorCode;
    }
}
