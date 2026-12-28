package com.shiwu.mall.member.dto.vo;

import lombok.Data;

/**
 * 本人账号安全摘要，不返回完整邮箱及认证版本
 */
@Data
public class SecuritySummaryVO {

    /**
     * 脱敏联系邮箱
     */
    private String maskedEmail;

    /**
     * 当前联系邮箱是否具有有效验证绑定
     */
    private boolean emailVerified;

    /**
     * 联系资料并发版本
     */
    private Integer contactVersion;
}
