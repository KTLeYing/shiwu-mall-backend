package com.shiwu.mall.search.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 搜索运营选项
 */
@Data
public class SearchOptionsVO {

    /**
     * 热门词状态选项
     */
    private List<SearchStatusVO> statuses;

}
