package com.shiwu.mall.admin.dto.vo;

import lombok.Data;

/**
 * 返回管理员工作台概况
 */
@Data
public class SummaryVO {

    /**
     * 管理员账号总数
     */
    private long adminCount;

    /**
     * 当前启用的管理员账号数
     */
    private long enabledAdminCount;

    /**
     * 角色总数
     */
    private long roleCount;
}
