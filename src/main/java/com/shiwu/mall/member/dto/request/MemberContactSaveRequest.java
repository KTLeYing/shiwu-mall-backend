package com.shiwu.mall.member.dto.request;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * 接收本人联系资料及独立版本
 */
@Data
public class MemberContactSaveRequest {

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
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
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
     * 当前联系资料版本
     */
    @NotNull(message = "资料版本不能为空")
    @Min(value = 0, message = "资料版本无效")
    private Integer contactVersion;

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
