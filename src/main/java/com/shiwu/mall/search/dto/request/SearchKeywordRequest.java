package com.shiwu.mall.search.dto.request;

import lombok.Data;

/**
 * 搜索词写入请求
 */
@Data
public class SearchKeywordRequest {

    /**
     * 规范化后最多六十四个 Unicode 码点
     */
    private String keyword;

}
