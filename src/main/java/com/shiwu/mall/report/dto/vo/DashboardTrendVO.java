package com.shiwu.mall.report.dto.vo;

import lombok.Data;

/**
 * 北京时间单个自然日内的下单及付款指标
 */
@Data
public class DashboardTrendVO {

    /**
     * 北京日期，格式为 yyyy-MM-dd
     */
    private String date;

    /**
     * 当日创建的订单数
     */
    private long orderCount;

    /**
     * 当日支付成功金额，整数分
     */
    private long paidAmount;
}
