package com.shiwu.mall.notification.dto.request;

import lombok.Data;

/**
 * 通知业务数据
 */
@Data
public class NotificationQueryRequest {

    /**
     * 当前页
     */
    private Integer page = 1;

    /**
     * 每页数量
     */
    private Integer pageSize = 10;

    /**
     * 只查询未读
     */
    private Boolean unreadOnly = false;

    /**
     * 通知类型
     */
    private String type;

    /**
     * 邮件投递状态
     */
    private String deliveryStatus;

    /**
     * 订单号关键词
     */
    private String orderNo;
}
