package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 会员账号安全请求
 */
@Data
public class EmailCodeVerifyRequest {

    /**
     * 八位数字邮件验证码
     */
    @NotNull(message = "八位数字邮件验证码不能为空")
    @Size(max = 256, message = "字段长度超出限制")
    private String code;

    /**
     * 联系资料并发版本
     */
    @NotNull(message = "联系资料并发版本不能为空")
    private Integer contactVersion;
}
