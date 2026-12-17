package com.shiwu.mall.admin.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 接收管理员账号启停请求
 */
@Data
public class ChangeStatusRequest {

    /**
     * 目标管理员 ID，使用不带前导零且不超过 Long 上限的正整数字符串
     */
    @NotBlank(message = "账号标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "账号标识不合法")
    @DecimalMax(value = "9223372036854775807", message = "账号标识不合法")
    private String userId;

    /**
     * 目标账号状态，1：启用，0：禁用
     */
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态不合法")
    @Max(value = 1, message = "状态不合法")
    private Integer status;
}
