package com.shiwu.mall.notification.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 通知独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum NotificationErrorCode implements ErrorCode {

    INVALID_REQUEST(150000, "通知请求参数无效"),
    NOT_FOUND(150001, "通知不存在"),
    RETRY_CONFLICT(150002, "仅投递失败的邮件允许重试");

    private final int code;
    private final String message;
}
