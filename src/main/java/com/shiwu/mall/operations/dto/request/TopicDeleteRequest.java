package com.shiwu.mall.operations.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 按版本删除首页专题
 */
@Data
public class TopicDeleteRequest {

    /**
     * 专题ID，以字符串传输
     */
    @NotBlank(message = "请选择专题")
    private String id;

    /**
     * 编辑版本
     */
    @NotNull(message = "请提供编辑版本")
    private Integer version;

}

