package com.shiwu.mall.member.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 操作指定版本的会员收货地址
 */
@Data
public class MemberAddressVersionRequest {

    /**
     * 地址标识
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 编辑版本号
     */
    @NotNull(message = "请提供版本号")
    @Min(value = 0, message = "版本号不正确")
    private Integer version;

}
