package com.shiwu.mall.common.exception;


import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 维护公共错误码，业务模块独立维护各自的错误码枚举
 */
@Getter
@AllArgsConstructor
public enum CommonErrorCode implements ErrorCode {

    INTERNAL_ERROR(-1, "系统异常，请稍后重试"),
    VALIDATION_ERROR(10000, "请求参数校验失败"),
    REQUEST_ERROR(10001, "请求不符合接口要求"),
    UNAUTHORIZED(10002, "请先登录后再操作"),
    FORBIDDEN(10003, "没有执行此操作的权限"),
    CSRF_INVALID(10010, "请求校验已失效，请重试");

    private final int code;

    private final String message;
}
