package com.shiwu.mall.admin.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回管理员账号分页结果
 */
@Data
public class PageVO {

    /**
     * 当前页的管理员账号列表
     */
    private List<AccountVO> records;

    /**
     * 符合条件的账号总条数
     */
    private long total;

    /**
     * 当前页码，从 1 开始
     */
    private int page;

    /**
     * 每页条数，当前接口允许 1 至 100 条
     */
    private int pageSize;
}
