package com.shiwu.mall.common.dto.vo;

import java.util.List;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 汇总字段校验失败的详细信息
 */
@Data
@NoArgsConstructor
public class ValidationErrorVO {

    /**
     * 字段校验错误列表，构造时保存不可修改的列表快照
     */
    private List<FieldViolationVO> errors = List.of();

    /**
     * 创建不可修改的字段错误列表快照
     */
    public ValidationErrorVO(List<FieldViolationVO> errors) {
        this.errors = List.copyOf(errors);
    }
}
