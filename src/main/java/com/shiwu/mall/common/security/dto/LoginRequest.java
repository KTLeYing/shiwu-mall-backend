package com.shiwu.mall.common.security.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 接收当前身份域的用户名密码登录请求
 */
@Data
public class LoginRequest {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
