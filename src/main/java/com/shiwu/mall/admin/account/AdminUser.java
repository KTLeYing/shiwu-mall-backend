package com.shiwu.mall.admin.account;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 保存管理员账号持久化字段
 */
@Data
@TableName("admin_user")
public class AdminUser {

    @TableId
    private Long id;

    private String username;

    private String passwordHash;

    private String displayName;

    private Integer status;

    private Long authVersion;
}
