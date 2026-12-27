package com.shiwu.mall.member.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护会员收藏与最近浏览业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum MemberEngagementErrorCode implements ErrorCode {

    MEMBER_NOT_FOUND(41000, "会员不存在"),
    PRODUCT_UNAVAILABLE(41001, "商品不存在或已下架"),
    FAVORITE_LIMIT(41002, "最多收藏500件商品"),
    INVALID_REQUEST(41003, "商品收藏或浏览请求无效"),
    STATE_CONFLICT(41004, "商品记录已变化，请重试");

    private final int code;

    private final String message;
}
