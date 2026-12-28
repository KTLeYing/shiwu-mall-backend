package com.shiwu.mall.operations.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 专题运营枚举选项
 */
@Data
public class TopicOptionsVO {

    /**
     * 可用状态枚举
     */
    private List<TopicStatusVO> statuses;

}

