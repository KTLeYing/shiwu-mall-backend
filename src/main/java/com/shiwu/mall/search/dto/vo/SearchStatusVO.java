package com.shiwu.mall.search.dto.vo;

import lombok.Data;

/**
 * 热门词状态选项
 */
@Data
public class SearchStatusVO {

    /**
     * 状态编码
     */
    private String code;

    /**
     * 状态中文描述
     */
    private String desc;

    /**
     * 数据库状态值
     */
    private Integer value;

}
