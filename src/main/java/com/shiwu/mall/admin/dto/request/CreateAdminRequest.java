package com.shiwu.mall.admin.dto.request;

import com.shiwu.mall.common.security.CredentialRules;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收后台管理员新增参数
 */
@Data
public class CreateAdminRequest {

    /**
     * 管理员登录用户名
     */
    @NotBlank(message = "用户名不能为空")
    @Size(max = 32, message = "用户名最多32个字符")
    private String username;

    /**
     * 管理员初始密码
     */
    @NotBlank(message = "密码不能为空")
    private String password;

    /**
     * 管理员展示名称
     */
    @NotBlank(message = "管理员名称不能为空")
    @Size(max = 64, message = "管理员名称最多64个字符")
    private String displayName;

    /**
     * 校验用户名格式
     */
    @AssertTrue(message = "用户名须为4至32位字母、数字、点、下划线或连字符")
    public boolean isUsernameValid() {
        return CredentialRules.usernameValid(username);
    }

    /**
     * 校验密码安全边界
     */
    @AssertTrue(message = "密码须为6至64个字符且UTF-8编码不超过72字节")
    public boolean isPasswordValid() {
        return CredentialRules.passwordValid(password);
    }
}
