package com.shiwu.mall.admin.mapper.row;

import java.time.LocalDateTime;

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

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
