package com.shiwu.mall.admin.mapper.row;

import lombok.Data;

/**
 * 映射后台权限查询结果
 */
@Data
public class AdminPermissionRow {

    private Long id;

    private String code;

    private String name;

    private String module;

    private String description;
}
