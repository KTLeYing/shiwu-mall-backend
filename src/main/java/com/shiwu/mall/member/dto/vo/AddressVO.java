package com.shiwu.mall.member.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
/**
 * 返回当前会员收货地址
 */
@Data
public class AddressVO {

    /**
     * 地址标识
     */
    private String id;

    /**
     * 收货人
     */
    private String recipient;

    /**
     * 手机号码
     */
    private String phone;

    /**
     * 省份
     */
    private String province;

    /**
     * 城市
     */
    private String city;

    /**
     * 区县
     */
    private String district;

    /**
     * 详细地址
     */
    private String detailAddress;

    /**
     * 是否默认地址
     */
    private Boolean isDefault;

    /**
     * 编辑版本号
     */
    private Integer version;

    /**
     * 创建时间使用UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间使用UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

}
