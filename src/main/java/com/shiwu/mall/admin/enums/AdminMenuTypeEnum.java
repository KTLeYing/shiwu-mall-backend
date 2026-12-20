package com.shiwu.mall.admin.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;

/**
 * 维护后台目录与页面菜单类型，数据库通过路由路径是否为空区分
 */
@Getter
@RequiredArgsConstructor
public enum AdminMenuTypeEnum {

    DIRECTORY("DIRECTORY", "目录"),

    PAGE("PAGE", "页面");

    private final String code;

    private final String desc;

    /**
     * 根据持久化的路由路径识别菜单类型
     */
    public static AdminMenuTypeEnum fromRoutePath(String routePath) {
        return StringUtils.hasText(routePath) ? PAGE : DIRECTORY;
    }
}
