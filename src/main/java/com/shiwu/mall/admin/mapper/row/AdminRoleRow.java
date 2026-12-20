package com.shiwu.mall.admin.mapper.row;

import lombok.Data;

/**
 * 映射后台角色查询结果
 */
@Data
public class AdminRoleRow {

    private Long id;

    private String code;

    private String name;

    private Integer status;

    private Integer sortOrder;

    private Integer builtIn;
}
