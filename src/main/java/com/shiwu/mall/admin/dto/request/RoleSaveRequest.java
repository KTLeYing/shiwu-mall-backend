package com.shiwu.mall.admin.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收角色新增或编辑参数
 */
@Data
public class RoleSaveRequest {

    /**
     * 角色 ID，编辑时填写
     */
    @Pattern(regexp = "[0-9]+", message = "角色ID格式不正确")
    private String id;

    /**
     * 角色编码，只允许大写字母、数字和下划线
     */
    @NotBlank(message = "角色编码不能为空")
    @Size(max = 64, message = "角色编码最多64个字符")
    @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "角色编码格式不正确")
    private String code;

    /**
     * 角色展示名称
     */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 64, message = "角色名称最多64个字符")
    private String name;

    /**
     * 角色状态，1：启用，0：禁用
     */
    @Min(value = 0, message = "角色状态不正确")
    @Max(value = 1, message = "角色状态不正确")
    private Integer status = 1;

    /**
     * 角色排序值
     */
    @Min(value = 0, message = "排序值不能小于0")
    private Integer sortOrder = 0;
}
