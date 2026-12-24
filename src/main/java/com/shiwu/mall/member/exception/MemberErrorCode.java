package com.shiwu.mall.member.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 维护会员模块独立业务错误码
 */
@Getter
@AllArgsConstructor
public enum MemberErrorCode implements ErrorCode {

    LOGIN_FAILED(40000, "账号或密码错误"),
    USERNAME_EXISTS(40001, "用户名已被使用"),
    LOGIN_TOO_FREQUENT(40002, "登录过于频繁，请稍后重试"),
    MEMBER_NOT_FOUND(40003, "会员不存在"),
    INVALID_REQUEST(40004, "会员请求参数无效"),
    STATUS_CONFLICT(40005, "会员状态已变化，请刷新后重试");

    private final int code;

    private final String message;
}
