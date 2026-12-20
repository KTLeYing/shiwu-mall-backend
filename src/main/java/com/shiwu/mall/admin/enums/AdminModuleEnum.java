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

    ADMIN("ADMIN", "管理后台");

    private final String code;

    private final String desc;
}
