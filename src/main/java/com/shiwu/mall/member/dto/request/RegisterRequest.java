package com.shiwu.mall.member.dto.request;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import com.shiwu.mall.common.security.CredentialRules;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收会员注册账号与昵称信息
 */
@Data
public class RegisterRequest {

    /**
     * 会员用户名，规范化后为 4 至 32 位字母、数字、点、下划线或连字符
     */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /**
     * 注册明文密码，6 至 64 个字符且 UTF-8 编码不超过 72 字节
     */
    @NotBlank(message = "密码不能为空")
    private String password;

    /**
     * 会员昵称，最多 64 个字符，未填写时使用规范化后的用户名
     */
    @Size(max = 64, message = "昵称最多64个字符")
    private String nickname;

    /**
     * 通知邮箱
     */
    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 256, message = "邮箱最多256个字符")
    private String email;

    /**
     * 大陆手机号
     */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "1[3-9][0-9]{9}", message = "请输入有效的大陆手机号")
    private String phone;

    /**
     * 性别编码
     */
    @NotBlank(message = "请选择性别")
    @Pattern(regexp = "MALE|FEMALE|UNDISCLOSED", message = "性别选项无效")
    private String gender;

    /**
     * 北京时间自然日生日
     */
    @NotNull(message = "生日不能为空")
    private LocalDate birthday;

    /**
     * 邮件通知开关，注册默认开启
     */
    private Boolean emailNotificationEnabled = true;

    /**
     * 生日须在1900年至北京时间今天之间
     */
    @AssertTrue(message = "生日须在1900年1月1日至今天之间")
    public boolean isBirthdayValid() {
        return birthday == null || (!birthday.isBefore(LocalDate.of(1900, 1, 1))
                && !birthday.isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai"))));
    }


    /**
     * 校验规范化后的账号格式
     */
    @AssertTrue(message = "用户名须为4至32位字母、数字、点、下划线或连字符")
    public boolean isUsernameValid() {
        return CredentialRules.usernameValid(username);
    }

    /**
     * 同时限制密码字符数和 UTF-8 字节数
     */
    @AssertTrue(message = "密码须为6至64个字符且UTF-8编码不超过72字节")
    public boolean isPasswordValid() {
        return CredentialRules.passwordValid(password);
    }
    /**
     * 在校验前规范化邮箱
     */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 在校验前移除手机号首尾空格
     */
    public void setPhone(String phone) {
        this.phone = phone == null ? null : phone.trim();
    }
}
