package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 后台会员启停请求，不允许修改认证字段
 */
@Data
public class MemberStatusRequest {

    /**
     * 会员 ID，使用正整数字符串
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String id;

    /**
     * 目标状态，1：启用，0：禁用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;
}
