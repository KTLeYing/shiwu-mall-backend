package com.shiwu.mall.admin.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 维护管理员模块独立业务错误码
 */
@Getter
@AllArgsConstructor
public enum AdminErrorCode implements ErrorCode {

    LOGIN_FAILED(30000, "账号或密码错误"),
    ACCOUNT_NOT_FOUND(30001, "管理员账号不存在"),
    LOGIN_TOO_FREQUENT(30002, "登录过于频繁，请稍后重试"),
    LAST_SUPER_ADMIN(30003, "至少保留一个可用超级管理员"),
    SELF_DISABLE_NOT_ALLOWED(30004, "不能禁用当前登录账号"),
    BUILT_IN_SUPER_PERMISSION_PROTECTED(30005, "不能撤销内置超级管理员权限");

    private final int code;

    private final String message;
}
