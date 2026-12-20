package com.shiwu.mall.admin.dto.vo;

import lombok.Data;

/**
 * 返回下拉选项的编码和描述
 */
@Data
public class EnumOptionVO {

    /**
     * 枚举编码
     */
    private String code;

    /**
     * 枚举描述
     */
    private String desc;

    /**
     * 创建枚举选项
     */
    public EnumOptionVO(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
