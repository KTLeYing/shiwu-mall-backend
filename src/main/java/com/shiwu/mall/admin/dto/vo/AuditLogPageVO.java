package com.shiwu.mall.admin.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回后台审计日志分页结果
 */
@Data
public class AuditLogPageVO {

    /**
     * 当前页码
     */
    private int page;

    /**
     * 每页数量
     */
    private int pageSize;

    /**
     * 记录总数
     */
    private long total;

    /**
     * 当前页审计记录
     */
    private List<AuditLogVO> records;
}
