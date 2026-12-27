package com.shiwu.mall.notification.dto.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 通知业务数据
 */
@Data
public class NotificationVO {

    /**
     * 消息ID
     */
    private String id;

    /**
     * 通知类型
     */
    private String type;

    /**
     * 类型说明
     */
    private String typeDesc;

    /**
     * 标题
     */
    private String title;

    /**
     * 安全正文
     */
    private String content;

    /**
     * 订单ID
     */
    private String orderId;

    /**
     * 订单号
     */
    private String orderNo;

    /**
     * 是否已读
     */
    private boolean read;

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
