package com.shiwu.mall.review.dto.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 公开评价专用投影，禁止携带会员与订单归属或管理字段
 */
@Data
public class PublicReviewVO {

    /**
     * 评价标识，以字符串返回
     */
    private String id;

    /**
     * 商品标识，以字符串返回
     */
    private String productId;

    /**
     * 商品名称快照
     */
    private String productName;

    /**
     * 购买规格名称快照
     */
    private String skuName;

    /**
     * 一至五星整数评分
     */
    private Integer rating;

    /**
     * 纯文本评价正文
     */
    private String content;

    /**
     * 已脱敏会员昵称快照
     */
    private String nickname;

    /**
     * 商家纯文本回复
     */
    private String reply;

    /**
     * 回复时间，UTC，历史空值保留
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime replyTime;

    /**
     * 创建时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}

