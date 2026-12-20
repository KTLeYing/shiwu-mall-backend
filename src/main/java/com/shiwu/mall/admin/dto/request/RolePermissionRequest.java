package com.shiwu.mall.admin.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 接收角色权限覆盖参数
 */
@Data
public class RolePermissionRequest {

    /**
     * 角色 ID
     */
    @Pattern(regexp = "[0-9]+", message = "角色ID格式不正确")
    private String roleId;

    /**
     * 权限 ID 列表
     */
    @NotNull(message = "权限列表不能为空")
    private List<@Pattern(regexp = "[0-9]+", message = "权限ID格式不正确") String> permissionIds;
}
