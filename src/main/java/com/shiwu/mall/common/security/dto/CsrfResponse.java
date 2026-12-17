package com.shiwu.mall.common.security.dto;

import lombok.Data;

/**
 * 返回当前会话的 CSRF 令牌信息
 */
@Data
public class CsrfResponse {

    private String headerName;

    private String parameterName;

    private String token;
}
