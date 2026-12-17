package com.shiwu.mall.common.security.dto;

import java.util.List;
import lombok.Data;

/**
 * 返回管理员角色与权限编目
 */
@Data
public class RoleResponse {

    private String id;

    private String code;

    private String name;

    private Integer status;

    private List<String> permissionCodes;
}
