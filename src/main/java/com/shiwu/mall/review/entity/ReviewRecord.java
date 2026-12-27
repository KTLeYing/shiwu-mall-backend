package com.shiwu.mall.review.entity;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 评价持久化记录，敏感归属和管理原因不得直接作为响应
 */
@Data
public class ReviewRecord {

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

    /**
     * 本人订单标识，以字符串返回
     */
    private String orderId;

    /**
     * 本人订单明细标识，以字符串返回
     */
    private String orderItemId;

    /**
     * 展示状态
     */
    private String status;

    /**
     * 并发修改版本
     */
    private Integer version;

    /**
     * 归属会员标识，以字符串保存
     */
    private String memberId;

    /**
     * 后台管理原因
     */
    private String moderationReason;

    /**
     * 创建人
     */
    private String createBy;

    /**
     * 更新人
     */
    private String updateBy;
}

