package com.shiwu.mall.admin.mapper.row;

import lombok.Data;

/**
 * 映射管理员分页查询结果
 */
@Data
public class AdminAccountRow {

    private Long id;

    private String username;

    private String displayName;

    private Integer status;
}
