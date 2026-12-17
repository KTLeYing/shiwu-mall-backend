package com.shiwu.mall.common.security.dto;

import lombok.Data;

/**
 * 返回管理员工作台概况
 */
@Data
public class SummaryResponse {

    private long adminCount;

    private long enabledAdminCount;

    private long roleCount;
}
