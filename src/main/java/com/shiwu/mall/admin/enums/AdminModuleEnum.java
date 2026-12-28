package com.shiwu.mall.admin.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护后台菜单和审计日志使用的业务模块编码
 */
@Getter
@RequiredArgsConstructor
public enum AdminModuleEnum {

    WORKBENCH("WORKBENCH", "工作台"),

    ADMIN("ADMIN", "管理后台"),

    PRODUCT("PRODUCT", "商品管理"),

    SEARCH("SEARCH", "商品搜索"),

    REVIEW("REVIEW", "商品评价"),

    OPERATIONS("OPERATIONS", "运营管理"),

    ORDER("ORDER", "订单管理"),

    REFUND("REFUND", "售后退款"),

    INVENTORY("INVENTORY", "库存管理"),

    PAYMENT("PAYMENT", "支付管理"),

    COUPON("COUPON", "优惠券"),

    NOTIFICATION("NOTIFICATION", "消息通知"),

    MEMBER("MEMBER", "会员管理");

    private final String code;

    private final String desc;
}
