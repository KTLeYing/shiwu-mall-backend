package com.shiwu.mall.common.dto.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 描述字段校验错误，不包含被拒绝的原始值
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FieldViolationVO {

    /**
     * 校验失败的字段名或参数名
     */
    private String field;

    /**
     * 对应字段的中文校验提示，不包含被拒绝的原始值
     */
    private String message;
}
