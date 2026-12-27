package com.shiwu.mall.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 邮件投递状态字典
 */
@Getter
@RequiredArgsConstructor
public enum DeliveryStatusEnum {

    PENDING("PENDING", "待投递"),
    SENDING("SENDING", "投递中"),
    SENT("SENT", "已投递"),
    FAILED("FAILED", "投递失败"),
    SKIPPED("SKIPPED", "已跳过") ;

    private final String code;
    private final String desc;
}
