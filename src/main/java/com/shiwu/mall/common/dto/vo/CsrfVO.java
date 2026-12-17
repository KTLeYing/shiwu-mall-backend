package com.shiwu.mall.common.dto.vo;

import lombok.Data;

/**
 * 返回当前会话的 CSRF 令牌信息
 */
@Data
public class CsrfVO {

    /**
     * 提交 CSRF 令牌时使用的请求头名称
     */
    private String headerName;

    /**
     * CSRF 令牌对应的表单参数名称
     */
    private String parameterName;

    /**
     * 当前会话的 CSRF 掩码令牌，写请求需按原值提交
     */
    private String token;
}
