package com.shiwu.mall.admin.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 接收角色或菜单启停参数
 */
@Data
public class StatusRequest {

    /**
     * 目标数据 ID
     */
    @Pattern(regexp = "[0-9]+", message = "ID格式不正确")
    private String id;

    /**
     * 状态，1：启用，0：禁用
     */
    @Min(value = 0, message = "状态不正确")
    @Max(value = 1, message = "状态不正确")
    private Integer status;
}
