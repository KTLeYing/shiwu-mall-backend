package com.shiwu.mall.admin.mapper.row;

import lombok.Data;

/**
 * 映射锁定角色查询结果
 */
@Data
public class AdminRoleLockRow {

    private String code;

    private Integer status;

    private Integer builtIn;
}
