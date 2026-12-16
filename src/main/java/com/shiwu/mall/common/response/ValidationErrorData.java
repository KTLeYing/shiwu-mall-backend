package com.shiwu.mall.common.response;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 汇总字段校验失败的详细信息
 */
@Data
@NoArgsConstructor
public class ValidationErrorData {

    private List<FieldViolation> errors = List.of();

    /**
     * 创建不可修改的字段错误列表快照
     */
    public ValidationErrorData(List<FieldViolation> errors) {
        this.errors = List.copyOf(errors);
    }
}
