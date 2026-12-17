package com.shiwu.mall.common.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 接收当前身份域的用户名密码登录请求
 */
@Data
public class LoginRequest {

    /**
     * 当前身份域的登录用户名，服务端统一规范化后校验
     */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /**
     * 登录明文密码，仅用于本次凭证校验
     */
    @NotBlank(message = "密码不能为空")
    private String password;
}
