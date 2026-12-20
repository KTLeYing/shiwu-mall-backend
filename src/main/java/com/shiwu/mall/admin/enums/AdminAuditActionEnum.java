package com.shiwu.mall.admin.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护后台审计日志的操作动作编码
 */
@Getter
@RequiredArgsConstructor
public enum AdminAuditActionEnum {

    CREATE("CREATE", "新增"),

    UPDATE("UPDATE", "修改"),

    DELETE("DELETE", "删除");

    private final String code;

    private final String desc;
}
