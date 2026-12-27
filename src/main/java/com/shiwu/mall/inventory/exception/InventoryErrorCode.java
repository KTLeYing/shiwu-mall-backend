package com.shiwu.mall.inventory.exception;

import com.shiwu.mall.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模块独立错误码
 */
@Getter
@RequiredArgsConstructor
public enum InventoryErrorCode implements ErrorCode {

    SKU_NOT_FOUND(63000, "库存规格不存在"),
    STOCK_INSUFFICIENT(63001, "商品库存不足"),
    ADJUST_INVALID(63002, "库存调整参数无效"),
    STOCK_LIMIT(63003, "库存调整后超出允许范围"),
    STATE_CONFLICT(63004, "库存预占状态不允许此操作"),
    WARNING_VERSION_CONFLICT(63005, "预警配置已更新，请刷新后重试");

    private final int code;

    private final String message;
}
