package com.shiwu.mall.admin.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 返回菜单管理所需的完整字段
 */
@Data
public class AdminMenuVO {

    /**
     * 菜单 ID，以字符串返回
     */
    private String id;

    /**
     * 父菜单 ID，根菜单为0
     */
    private String parentId;

    /**
     * 菜单名称
     */
    private String name;

    /**
     * 所属业务模块编码
     */
    private String module;

    /**
     * 菜单类型编码，DIRECTORY：目录，PAGE：页面
     */
    private String menuType;

    /**
     * 前端路由名称
     */
    private String routeName;

    /**
     * 前端路由路径
     */
    private String routePath;

    /**
     * 访问菜单所需权限编码
     */
    private String permissionCode;

    /**
     * 菜单排序值
     */
    private Integer sortOrder;

    /**
     * 菜单状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
