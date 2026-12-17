package com.shiwu.mall.common.security.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 接收管理员账号启停请求
 */
@Data
public class ChangeStatusRequest {

    @NotBlank(message = "账号标识不能为空")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "账号标识不合法")
    @DecimalMax(value = "9223372036854775807", message = "账号标识不合法")
    private String userId;

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态不合法")
    @Max(value = 1, message = "状态不合法")
    private Integer status;
}
