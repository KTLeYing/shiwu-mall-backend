package com.shiwu.mall.notification.dto.request;

import lombok.Data;

/**
 * 通知业务数据
 */
@Data
public class NotificationIdRequest {

    /**
     * 通知ID或后台投递ID
     */
    private String id;
}
