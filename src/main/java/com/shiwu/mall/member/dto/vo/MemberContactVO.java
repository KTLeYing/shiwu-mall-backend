package com.shiwu.mall.member.dto.vo;

import lombok.Data;

/**
 * 仅本人可读取的联系资料
 */
@Data
public class MemberContactVO {

    /**
     * 邮箱
     */
    private String email;

    /**
     * 手机号
     */
    private String phone;

    /**
     * 性别编码
     */
    private String gender;

    /**
     * 生日，历史缺失为空字符串
     */
    private String birthday;

    /**
     * 邮件通知开关
     */
    private boolean emailNotificationEnabled;

    /**
     * 联系资料版本
     */
    private int contactVersion;
}
