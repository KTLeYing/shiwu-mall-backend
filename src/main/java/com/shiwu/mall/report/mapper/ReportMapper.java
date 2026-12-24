package com.shiwu.mall.report.mapper;

import java.time.LocalDateTime;
import java.util.List;
import com.shiwu.mall.report.dto.ReportDayRange;
import com.shiwu.mall.report.dto.vo.DashboardHotProductVO;
import com.shiwu.mall.report.dto.vo.DashboardTrendVO;
import com.shiwu.mall.report.dto.vo.DashboardVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 独立聚合订单、会员和商品快照，避免明细连接放大金额
 */
@Mapper
public interface ReportMapper {

    /**
     * 查询全量指标及北京今日新增会员
     */
    DashboardVO summary(@Param("todayStart") LocalDateTime todayStart, @Param("todayEnd") LocalDateTime todayEnd);

    /**
     * 按 UTC 区间分别聚合每个自然日，空日期同样返回零值
     */
    List<DashboardTrendVO> trend(@Param("days") List<ReportDayRange> days);

    /**
     * 按指定区间的历史支付时间统计热销前十名
     */
    List<DashboardHotProductVO> hotProducts(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
