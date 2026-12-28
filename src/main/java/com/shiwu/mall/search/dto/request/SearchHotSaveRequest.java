package com.shiwu.mall.search.dto.request;

import lombok.Data;

/**
 * 后台热门词保存请求
 */
@Data
public class SearchHotSaveRequest {

    /**
     * 热门词字符串 ID，新增留空
     */
    private String id;

    /**
     * 搜索词
     */
    private String keyword;

    /**
     * 启停值，1 启用，0 停用
     */
    private Integer status;

    /**
     * 升序排序值
     */
    private Integer sortOrder;

    /**
     * 编辑版本，新增可留空
     */
    private Integer version;

}
