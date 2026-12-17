package com.shiwu.mall.admin.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回当前管理员身份与角色权限
 */
@Data
public class AdminMeVO {

    /**
     * 当前管理员 ID，以字符串返回避免前端数字精度丢失
     */
    private String id;

    /**
     * 当前管理员登录用户名
     */
    private String username;

    /**
     * 当前管理员展示名称
     */
    private String displayName;

    /**
     * 当前管理员启用角色的编码列表
     */
    private List<String> roleCodes;

    /**
     * 当前管理员角色授予的权限编码列表
     */
    private List<String> permissionCodes;
}
