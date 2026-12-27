package com.shiwu.mall.order.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模块独立错误码
 */
@Getter
@RequiredArgsConstructor
public enum OrderErrorCode implements ErrorCode {

    INVALID_REQUEST(62000, "结算参数无效"),
    ORDER_NOT_FOUND(62001, "订单不存在"),
    PRICE_CHANGED(62002, "商品价格已变化，请重新确认"),
    REQUEST_CONFLICT(62003, "该请求标识已用于不同的结算内容"),
    STATE_CONFLICT(62004, "当前订单状态不允许此操作"),
    PRODUCT_UNAVAILABLE(62005, "商品不存在或已下架"),
    CART_MISMATCH(62006, "购物车商品或数量已变化"),
    MEMBER_NOT_FOUND(62007, "会员不存在"),
    ADDRESS_CHANGED(62008, "收货地址已变化，请重新确认"),
    LOGISTICS_INVALID(62009, "请填写有效的物流公司和运单号"),
    LOGISTICS_CONFLICT(62010, "订单已发货，物流信息不一致"),
    EXPORT_LIMIT(62011, "导出订单不能超过5000条，请缩小筛选范围");

    private final int code;

    private final String message;
}
