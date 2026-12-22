package com.shiwu.mall.admin.mapper.row;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 映射后台菜单查询结果
 */
@Data
public class AdminMenuRow {

    private Long id;

    private Long parentId;

    private String name;

    private String module;

    private String routeName;

    private String routePath;

    private String permissionCode;

    private Integer sortOrder;

    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
