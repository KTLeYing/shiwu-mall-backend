package com.shiwu.mall.member.account;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 保存会员账号持久化字段
 */
@Data
@TableName("member_user")
public class MemberUser {

    @TableId
    private Long id;

    private String username;

    private String passwordHash;

    private String nickname;

    private Integer status;

    private Long authVersion;
}
