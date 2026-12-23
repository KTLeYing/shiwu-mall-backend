package com.shiwu.mall.member.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护收货地址模块独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum MemberAddressErrorCode implements ErrorCode {

    ADDRESS_NOT_FOUND(61000, "收货地址不存在"),
    ADDRESS_LIMIT(61001, "最多保存20个收货地址"),
    VERSION_CONFLICT(61002, "地址已被修改请刷新后重试"),
    ADDRESS_INVALID(61003, "请填写完整有效的收货地址"),
    MEMBER_NOT_FOUND(61004, "会员账号不存在");

    private final int code;

    private final String message;
}
