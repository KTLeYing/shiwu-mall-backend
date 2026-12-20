package com.shiwu.mall.admin.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 维护后台审计日志的目标类型编码
 */
@Getter
@RequiredArgsConstructor
public enum AdminAuditTargetEnum {

    ADMIN_USER("ADMIN_USER", "管理员账号"),

    ROLE("ROLE", "角色"),

    PERMISSION("PERMISSION", "权限"),

    MENU("MENU", "菜单");

    private final String code;

    private final String desc;
}
