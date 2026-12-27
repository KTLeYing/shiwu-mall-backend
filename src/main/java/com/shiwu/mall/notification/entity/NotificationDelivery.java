package com.shiwu.mall.notification.entity;

import lombok.Data;

/**
 * 通知业务数据
 */
@Data
public class NotificationDelivery {

    /**
     * 投递ID
     */
    private String id;

    /**
     * 会员ID
     */
    private String memberId;

    /**
     * 事件时邮箱快照，禁止对外响应
     */
    private String recipient;

    /**
     * 邮件标题
     */
    private String title;

    /**
     * 安全正文
     */
    private String content;

    /**
     * 尝试次数
     */
    private int attempts;
}
