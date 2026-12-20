package com.shiwu.mall.admin.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回当前管理员可见的菜单节点
 */
@Data
public class MenuVO {

    /**
     * 菜单 ID，以字符串返回
     */
    private String id;

    /**
     * 菜单展示名称
     */
    private String name;

    /**
     * 所属业务模块编码
     */
    private String module;

    /**
     * 前端静态路由白名单中的路由名称
     */
    private String routeName;

    /**
     * 前端站内路由路径
     */
    private String routePath;

    /**
     * 当前菜单下可见的子菜单列表，叶子节点可为空
     */
    private List<MenuVO> children;
}
