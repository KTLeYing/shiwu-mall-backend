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
    STATUS_CONFLICT(40005, "会员状态已变化，请刷新后重试"),
    PROFILE_VERSION_CONFLICT(40006, "资料已更新，请刷新后重试"),
    AVATAR_INVALID(40007, "头像须为不超过2MB的有效JPG或PNG图片"),
    AVATAR_NOT_FOUND(40008, "尚未设置头像"),
    MEMBER_NO_CONFLICT(40009, "会员编号生成失败，请重试"),
    CONTACT_VERSION_CONFLICT(40010, "联系资料已更新，请刷新后重试"),
    SECURITY_CREDENTIAL_INVALID(40011, "当前凭证校验失败"),
    SECURITY_CODE_INVALID(40012, "验证码无效或已过期"),
    SECURITY_TOO_FREQUENT(40013, "请求过于频繁，请稍后重试"),
    EMAIL_VERIFICATION_UNAVAILABLE(40014, "邮箱无法完成验证，请稍后重试");

    private final int code;

    private final String message;
}
