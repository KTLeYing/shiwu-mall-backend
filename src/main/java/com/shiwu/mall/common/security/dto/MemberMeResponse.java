package com.shiwu.mall.common.security.dto;

import lombok.Data;

/**
 * 返回当前会员基本身份
 */
@Data
public class MemberMeResponse {

    private String id;

    private String username;

    private String nickname;
}
