package com.shiwu.mall.search.dto.vo;

import lombok.Data;

/**
 * 公开热词或当前会员历史投影
 */
@Data
public class SearchKeywordVO {

    /**
     * 记录字符串 ID
     */
    private String id;

    /**
     * 规范化搜索词
     */
    private String keyword;

}
