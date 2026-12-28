package com.shiwu.mall.search.dto.vo;

import lombok.Data;

/**
 * 公开可见商品联想投影
 */
@Data
public class SearchSuggestionVO {

    /**
     * 商品字符串 ID
     */
    private String productId;

    /**
     * 商品名称
     */
    private String name;

}
