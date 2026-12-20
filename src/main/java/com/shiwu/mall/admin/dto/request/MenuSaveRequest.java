package com.shiwu.mall.admin.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收菜单新增或编辑参数
 */
@Data
public class MenuSaveRequest {

    /**
     * 菜单 ID，编辑时填写
     */
    @Pattern(regexp = "[0-9]+", message = "菜单ID格式不正确")
    private String id;

    /**
     * 父菜单 ID，根菜单填写0
     */
    @Pattern(regexp = "0|[1-9][0-9]*", message = "父菜单ID格式不正确")
    private String parentId = "0";

    /**
     * 菜单名称
     */
    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 64, message = "菜单名称最多64个字符")
    private String name;

    /**
     * 所属业务模块编码
     */
    @NotBlank(message = "所属业务模块不能为空")
    @Size(max = 32, message = "所属业务模块最多32个字符")
    private String module = "ADMIN";

    /**
     * 前端路由名称
     */
    @NotBlank(message = "路由名称不能为空")
    @Size(max = 64, message = "路由名称最多64个字符")
    @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9_-]*", message = "路由名称格式不正确")
    private String routeName;

    /**
     * 前端站内路由路径
     */
    @NotBlank(message = "路由路径不能为空")
    @Size(max = 256, message = "路由路径最多256个字符")
    @Pattern(regexp = "/[a-zA-Z0-9/_-]*", message = "路由路径格式不正确")
    private String routePath;

    /**
     * 访问菜单所需的权限编码，目录菜单可为空
     */
    @Size(max = 128, message = "权限编码最多128个字符")
    private String permissionCode;

    /**
     * 菜单排序值
     */
    @Min(value = 0, message = "排序值不能小于0")
    private Integer sortOrder = 0;

    /**
     * 菜单状态，1：启用，0：禁用
     */
    @Min(value = 0, message = "菜单状态不正确")
    @Max(value = 1, message = "菜单状态不正确")
    private Integer status = 1;
}
