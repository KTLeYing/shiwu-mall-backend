package com.shiwu.mall.cart.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护购物车模块独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum CartErrorCode implements ErrorCode {

    ITEM_NOT_FOUND(60000, "购物车商品不存在"),
    PRODUCT_UNAVAILABLE(60001, "商品不存在或已下架"),
    QUANTITY_INVALID(60002, "购买数量必须为1至99"),
    STOCK_INSUFFICIENT(60003, "商品库存不足"),
    CART_LIMIT(60004, "购物车最多添加100种商品"),
    VERSION_CONFLICT(60005, "数据已被修改请刷新后重试"),
    SELECTION_INVALID(60006, "请选择有效的购物车商品"),
    MEMBER_NOT_FOUND(60007, "会员账号不存在");

    private final int code;

    private final String message;
}
