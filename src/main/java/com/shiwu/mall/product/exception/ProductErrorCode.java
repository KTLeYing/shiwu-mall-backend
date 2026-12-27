package com.shiwu.mall.product.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护商品模块独立业务错误码
 */
@Getter
@RequiredArgsConstructor
public enum ProductErrorCode implements ErrorCode {

    PRODUCT_NOT_FOUND(50000, "商品不存在或已下架"),
    CATEGORY_NOT_FOUND(50001, "商品分类不存在"),
    CATEGORY_DISABLED(50002, "商品分类或上级分类已停用"),
    CATEGORY_CYCLE(50003, "父分类不能是当前分类或其子分类"),
    CATEGORY_NAME_EXISTS(50004, "同级分类名称已存在"),
    CATEGORY_IN_USE(50005, "分类下存在商品或子分类，不能删除"),
    IMAGE_COUNT_INVALID(50006, "商品图片必须为 1 至 10 张，且不能重复"),
    IMAGE_INVALID(50007, "请上传有效的 JPG 或 PNG 图片，单张不超过 5 MB"),
    IMAGE_NOT_FOUND(50008, "图片不存在，请重新上传"),
    VERSION_CONFLICT(50009, "数据已被其他人修改，请刷新后重试"),
    PRODUCT_ON_SALE(50010, "请先下架商品再删除"),
    BANNER_NOT_FOUND(50011, "轮播图不存在"),
    PRICE_RANGE_INVALID(50012, "最高价格不能小于最低价格"),
    PRODUCT_IN_USE(50013, "商品已被轮播图引用，请先解除关联"),
    INVENTORY_HELD(50014, "商品存在待处理订单预占库存，不能删除"),
    STOCK_LIMIT(50015, "可用与预占总库存超出允许范围，请调整库存"),
    REFUNDABLE_ORDER_EXISTS(50016, "商品存在已支付未发货订单，请保留商品以处理售后"),
    SPECIFICATION_INVALID(50017, "规格定义或组合无效，请检查数量、重复值和售价库存"),
    SKU_ID_INVALID(50018, "规格不属于当前商品或组合已改变，请刷新后新增组合"),
    SKU_HELD(50019, "规格存在待支付订单预占，暂不能停用"),
    SKU_COMBINATION_EXISTS(50020, "规格组合重复，请刷新后重试"),
    BATCH_DUPLICATE(50021, "批量操作不能包含重复商品");

    private final int code;

    private final String message;
}
