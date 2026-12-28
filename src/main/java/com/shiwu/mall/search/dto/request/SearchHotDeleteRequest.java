package com.shiwu.mall.search.dto.request;

import lombok.Data;

/**
 * 后台热门词删除请求
 */
@Data
public class SearchHotDeleteRequest {

    /**
     * 热门词字符串 ID
     */
    private String id;

    /**
     * 编辑版本
     */
    private Integer version;

}
