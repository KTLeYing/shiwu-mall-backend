package com.shiwu.mall.admin.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 保存管理员账号持久化字段
 */
@Data
@TableName("shiwu_admin_user")
public class AdminUser {

    /**
     * 雪花算法生成的管理员主键 ID
     */
    @TableId
    private Long id;

    /**
     * 管理员登录用户名，去除首尾空格并统一为小写
     */
    private String username;

    /**
     * 包含算法标识的 BCrypt 密码摘要
     */
    private String passwordHash;

    /**
     * 管理员展示名称
     */
    private String displayName;

    /**
     * 账号状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 认证版本号，账号状态或权限变更时递增以使旧会话失效
     */
    private Long authVersion;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间，由业务更新时维护
     */
    private LocalDateTime updateTime;

    /**
     * 创建人标识，系统初始化使用 SYSTEM，业务操作使用账号 ID
     */
    private String createBy;

    /**
     * 最后更新人标识，由业务更新时维护
     */
    private String updateBy;
}
