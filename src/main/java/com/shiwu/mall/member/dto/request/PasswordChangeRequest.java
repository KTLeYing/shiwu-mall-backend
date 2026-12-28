package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 会员账号安全请求
 */
@Data
public class PasswordChangeRequest {

    /**
     * 当前密码
     */
    @NotNull(message = "当前密码不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String currentPassword;

    /**
     * 新密码，6至64个Unicode码点且UTF-8不超过72字节
     */
    @NotNull(message = "新密码不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String newPassword;
}
