package com.shiwu.mall.common.security.dto;

import java.util.List;
import lombok.Data;

/**
 * 返回当前管理员身份与角色权限
 */
@Data
public class AdminMeResponse {

    private String id;

    private String username;

    private String displayName;

    private List<String> roleCodes;

    private List<String> permissionCodes;
}
