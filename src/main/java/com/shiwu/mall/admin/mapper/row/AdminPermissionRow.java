package com.shiwu.mall.admin.mapper.row;

import java.time.LocalDateTime;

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

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
