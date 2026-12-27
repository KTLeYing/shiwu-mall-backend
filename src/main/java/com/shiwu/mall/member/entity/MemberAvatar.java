package com.shiwu.mall.member.entity;

import lombok.Data;

/**
 * 保存本人当前头像的安全重编码内容
 */
@Data
public class MemberAvatar {

    /**
     * 真实图片类型，只能为 JPG 或 PNG
     */
    private String contentType;

    /**
     * 共享数据库中的当前头像内容
     */
    private byte[] content;
}
