package com.shiwu.mall.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收权限新增或编辑参数
 */
@Data
public class PermissionSaveRequest {

    /**
     * 权限 ID，编辑时填写
     */
    @Pattern(regexp = "^$|[0-9]+", message = "权限ID格式不正确")
    private String id;

    /**
     * 权限编码
     */
    @NotBlank(message = "权限编码不能为空")
    @Size(max = 128, message = "权限编码最多128个字符")
    @Pattern(regexp = "[a-z0-9:_-]+", message = "权限编码格式不正确")
    private String code;

    /**
     * 权限名称
     */
    @NotBlank(message = "权限名称不能为空")
    @Size(max = 64, message = "权限名称最多64个字符")
    private String name;

    /**
     * 所属业务模块
     */
    @NotBlank(message = "所属模块不能为空")
    @Size(max = 32, message = "所属模块最多32个字符")
    private String module;

    /**
     * 权限描述
     */
    @Size(max = 256, message = "权限描述最多256个字符")
    private String description;
}
