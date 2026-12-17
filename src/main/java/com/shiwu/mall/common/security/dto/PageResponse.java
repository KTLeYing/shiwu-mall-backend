package com.shiwu.mall.common.security.dto;

import java.util.List;
import lombok.Data;

/**
 * 返回管理员账号分页结果
 */
@Data
public class PageResponse {

    private List<AccountResponse> records;

    private long total;

    private int page;

    private int pageSize;
}
