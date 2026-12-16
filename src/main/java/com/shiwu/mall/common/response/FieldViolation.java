package com.shiwu.mall.common.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 描述字段校验错误，不包含被拒绝的原始值
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FieldViolation {

    private String field;

    private String message;
}
