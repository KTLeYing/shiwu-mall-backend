package com.shiwu.mall.admin.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.List;

import lombok.Data;

/**
 * 返回管理员列表中的账号信息
 */
@Data
public class AccountVO {

    /**
     * 管理员 ID，以字符串返回避免前端数字精度丢失
     */
    private String id;

    /**
     * 管理员登录用户名
     */
    private String username;

    /**
     * 管理员展示名称
     */
    private String displayName;

    /**
     * 账号状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 管理员当前启用角色的编码列表
     */
    private List<String> roleCodes;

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
