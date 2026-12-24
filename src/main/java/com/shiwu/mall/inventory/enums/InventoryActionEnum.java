package com.shiwu.mall.inventory.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import java.util.Arrays;

/**
 * 库存流水动作和中文说明
 */
@Getter
@RequiredArgsConstructor
public enum InventoryActionEnum {

    RESERVE("RESERVE", "下单预占"),
    CONFIRM("CONFIRM", "支付确认"),
    RELEASE("RELEASE", "取消释放"),
    REFUND("REFUND", "退款回补"),
    ADJUST("ADJUST", "人工调整");

    private final String code;

    private final String desc;

    /**
     * 读取历史流水动作说明
     */
    public static String description(String code) {
        return Arrays.stream(values()).filter(action -> action.code.equals(code)).map(InventoryActionEnum::getDesc).findFirst().orElse("未知动作");
    }
}
