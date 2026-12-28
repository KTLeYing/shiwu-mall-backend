package com.shiwu.mall.operations.dto.vo;

import lombok.Data;

/**
 * 专题状态选项
 */
@Data
public class TopicStatusVO {

    /**
     * 状态编码
     */
    private String code;

    /**
     * 状态描述
     */
    private String desc;

    /**
     * 状态值
     */
    private Integer value;

}

