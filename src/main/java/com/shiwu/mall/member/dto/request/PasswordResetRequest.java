package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 会员账号安全请求
 */
@Data
public class PasswordResetRequest {

    /**
     * 登录用户名
     */
    @NotNull(message = "登录用户名不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String username;

    /**
     * 已验证联系邮箱
     */
    @NotNull(message = "已验证联系邮箱不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String email;

    /**
     * 八位数字邮件验证码
     */
    @NotNull(message = "八位数字邮件验证码不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String code;

    /**
     * 新密码，6至64个Unicode码点且UTF-8不超过72字节
     */
    @NotNull(message = "新密码不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String newPassword;
}
