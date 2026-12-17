package com.shiwu.mall.common.security.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 接收会员注册账号与昵称信息
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    @Size(max = 64, message = "昵称最多64个字符")
    private String nickname;

    /**
     * 校验规范化后的账号格式
     */
    @AssertTrue(message = "用户名须为4至32位字母、数字、点、下划线或连字符")
    public boolean isUsernameValid() {
        return com.shiwu.mall.common.security.CredentialRules.usernameValid(username);
    }

    /**
     * 同时限制密码字符数和 UTF-8 字节数
     */
    @AssertTrue(message = "密码须为10至64个字符且UTF-8编码不超过72字节")
    public boolean isPasswordValid() {
        return com.shiwu.mall.common.security.CredentialRules.passwordValid(password);
    }
}
