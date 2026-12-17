package com.shiwu.mall.member.dto.vo;

import lombok.Data;

/**
 * 返回当前会员基本身份
 */
@Data
public class MemberMeVO {

    /**
     * 当前会员 ID，以字符串返回避免前端数字精度丢失
     */
    private String id;

    /**
     * 当前会员登录用户名
     */
    private String username;

    /**
     * 当前会员展示昵称
     */
    private String nickname;
}
