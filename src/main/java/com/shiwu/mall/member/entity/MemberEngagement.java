package com.shiwu.mall.member.entity;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 会员商品收藏或浏览持久化记录
 */
@Data
public class MemberEngagement {

    /**
     * 记录 ID，以字符串映射雪花标识
     */
    private String id;

    /**
     * 会员 ID，以字符串映射
     */
    private String memberId;

    /**
     * 商品 ID，以字符串映射
     */
    private String productId;

    /**
     * 收藏或浏览时的商品名称快照
     */
    private String productName;

    /**
     * 封面图片 ID 快照，不代表公开访问授权
     */
    private String coverId;

    /**
     * 最近浏览 UTC 时间
     */
    private LocalDateTime visitedTime;

    /**
     * 创建 UTC 时间
     */
    private LocalDateTime createTime;

    /**
     * 更新 UTC 时间
     */
    private LocalDateTime updateTime;

    /**
     * 创建会员 ID
     */
    private String createBy;

    /**
     * 更新会员 ID
     */
    private String updateBy;
}
