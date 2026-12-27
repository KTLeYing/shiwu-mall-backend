package com.shiwu.mall.notification.dto.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 后台邮件投递视图
 */
@Data
public class AdminNotificationVO {

    /**
     * 投递ID，列表主键
     */
    private String id;

    /**
     * 消息ID
     */
    private String messageId;

    /**
     * 投递ID
     */
    private String deliveryId;

    /**
     * 消息类型
     */
    private String type;

    /**
     * 消息类型说明
     */
    private String typeDesc;

    /**
     * 标题
     */
    private String title;

    /**
     * 订单ID
     */
    private String orderId;

    /**
     * 订单号
     */
    private String orderNo;

    /**
     * 脱敏邮箱
     */
    private String emailMasked;

    /**
     * 投递状态
     */
    private String deliveryStatus;

    /**
     * 投递状态说明
     */
    private String deliveryStatusDesc;

    /**
     * 已尝试次数
     */
    private int attempts;

    /**
     * 安全错误摘要
     */
    private String lastError;

    /**
     * UTC下次尝试时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime nextAttemptTime;

    /**
     * UTC创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * UTC更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
