package com.shiwu.mall.report.dto.vo;

import java.util.List;
import lombok.Data;

/**
 * 运营看板全量指标与指定日期范围内的趋势
 */
@Data
public class DashboardVO {

    /**
     * 全量订单数，包含未支付订单
     */
    private long orderCount;

    /**
     * 历史已支付金额，整数分，不随后续退款减少
     */
    private long paidAmount;

    /**
     * 当前可发货订单数，排除待审核及已退款售后
     */
    private long pendingShipmentCount;

    /**
     * 北京时间今日新增会员数
     */
    private long todayMemberCount;

    /**
     * 全量会员数
     */
    private long memberCount;

    /**
     * 成功退款总金额，整数分
     */
    private long refundAmount;

    /**
     * 支付总金额减成功退款金额，整数分
     */
    private long netPaidAmount;

    /**
     * 当前支付能力为模拟支付，指标仅供演示
     */
    private boolean demo;

    /**
     * 按北京时间升序排列且补齐零值的每日趋势
     */
    private List<DashboardTrendVO> trend;

    /**
     * 指定范围内已支付订单的前十件热销商品
     */
    private List<DashboardHotProductVO> hotProducts;
}
