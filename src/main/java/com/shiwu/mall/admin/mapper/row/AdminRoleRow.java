package com.shiwu.mall.admin.mapper.row;

import java.time.LocalDateTime;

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

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
