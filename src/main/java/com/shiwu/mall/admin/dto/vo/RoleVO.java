package com.shiwu.mall.admin.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.List;

import lombok.Data;

/**
 * 返回管理员角色与权限编目
 */
@Data
public class RoleVO {

    /**
     * 角色 ID，以字符串返回
     */
    private String id;

    /**
     * 角色编码，例如 OPERATOR、ADMIN、SUPER_ADMIN
     */
    private String code;

    /**
     * 角色展示名称
     */
    private String name;

    /**
     * 角色状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 角色展示排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 该角色关联的权限编码列表
     */
    private List<String> permissionCodes;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
