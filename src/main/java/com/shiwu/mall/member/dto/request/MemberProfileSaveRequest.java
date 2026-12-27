package com.shiwu.mall.member.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

/**
 * 保存本人资料，会员身份和编号由服务端确定
 */
@Data
public class MemberProfileSaveRequest {

    /**
     * 去除首尾空白后为一至六十四字的昵称
     */
    @NotBlank(message = "请输入昵称")
    @Size(max = 64, message = "昵称不能超过64字")
    private String nickname;

    /**
     * 编辑时取得的资料版本，只接受非负整数
     */
    @NotNull(message = "缺少资料版本")
    @Min(value = 0, message = "资料版本无效")
    private Integer profileVersion;

    /**
     * 可选的新头像文件
     */
    private MultipartFile file;

    /**
     * 是否删除当前头像，不能与新文件同时使用
     */
    private Boolean removeAvatar = false;

    /**
     * 与昵称头像一起保存的联系资料，旧客户端可以不提供
     */
    @Valid
    private MemberContactSaveRequest contact;

    /**
     * 在字段校验前统一清理昵称首尾空白
     */
    public void setNickname(String nickname) {
        this.nickname = nickname == null ? null : nickname.trim();
    }
}
