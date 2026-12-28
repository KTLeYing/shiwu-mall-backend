package com.shiwu.mall.search.dto.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 后台热门词投影
 */
@Data
public class SearchHotVO {

    /**
     * 热门词字符串 ID
     */
    private String id;

    /**
     * 规范化搜索词
     */
    private String keyword;

    /**
     * 启停值
     */
    private Integer status;

    /**
     * 状态中文描述
     */
    private String statusDesc;

    /**
     * 升序排序值
     */
    private Integer sortOrder;

    /**
     * 编辑版本
     */
    private Integer version;

    /**
     * 创建 UTC 时间
     */
    private LocalDateTime createTime;

    /**
     * 更新 UTC 时间
     */
    private LocalDateTime updateTime;

}
