package com.shiwu.mall.notification.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 通知业务数据
 */
@Data
public class NotificationPageVO {

    /**
     * 分页记录
     */
    private List<NotificationVO> records;

    /**
     * 总记录数
     */
    private long total;

    /**
     * 当前页
     */
    private int page;

    /**
     * 每页数量
     */
    private int pageSize;
}
