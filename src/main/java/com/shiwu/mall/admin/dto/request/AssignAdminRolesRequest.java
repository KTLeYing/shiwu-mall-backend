package com.shiwu.mall.admin.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 接收管理员角色授权参数
 */
@Data
public class AssignAdminRolesRequest {

    /**
     * 管理员 ID
     */
    @Pattern(regexp = "[0-9]+", message = "管理员ID格式不正确")
    private String userId;

    /**
     * 角色 ID 列表，至少保留一个角色
     */
    @NotEmpty(message = "角色列表不能为空")
    private List<@Pattern(regexp = "[0-9]+", message = "角色ID格式不正确") String> roleIds;
}
