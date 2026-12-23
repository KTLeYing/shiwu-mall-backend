package com.shiwu.mall.member.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 保存当前会员收货地址
 */
@Data
public class MemberAddressSaveRequest {

    /**
     * 地址标识新增时为空
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 收货人
     */
    @NotBlank(message = "请输入收货人")
    @Size(max = 32, message = "收货人最多32字")
    private String recipient;

    /**
     * 手机号码
     */
    @NotBlank(message = "请输入手机号码")
    @Pattern(regexp = "[0-9]{11}", message = "请输入11位手机号码")
    private String phone;

    /**
     * 省份
     */
    @NotBlank(message = "请输入省份")
    @Size(max = 64, message = "省份最多64字")
    private String province;

    /**
     * 城市
     */
    @NotBlank(message = "请输入城市")
    @Size(max = 64, message = "城市最多64字")
    private String city;

    /**
     * 区县
     */
    @NotBlank(message = "请输入区县")
    @Size(max = 64, message = "区县最多64字")
    private String district;

    /**
     * 详细地址
     */
    @NotBlank(message = "请输入详细地址")
    @Size(max = 256, message = "详细地址最多256字")
    private String detailAddress;

    /**
     * 是否默认地址
     */
    @NotNull(message = "请选择默认状态")
    private Boolean isDefault;

    /**
     * 编辑版本号修改时必填
     */
    @Min(value = 0, message = "版本号不正确")
    private Integer version;

}
