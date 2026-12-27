package com.shiwu.mall.notification.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 后台邮件投递视图
 */
@Data
public class AdminNotificationPageVO {

    /**
     * 分页记录
     */
    private List<AdminNotificationVO> records;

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
