package com.shiwu.mall.report.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.CommonErrorCode;
import com.shiwu.mall.report.dto.ReportDayRange;
import com.shiwu.mall.report.dto.vo.DashboardVO;
import com.shiwu.mall.report.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以北京自然日生成运营指标，数据库时间始终采用 UTC
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");

    private final ReportMapper reportMapper;

    /**
     * 提供全量概况和包含今日的七日或三十日趋势
     */
    @Transactional(readOnly = true)
    public DashboardVO dashboard(int days) {
        if (days != 7 && days != 30) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR);
        }
        List<ReportDayRange> ranges = dayRanges(LocalDate.now(BEIJING), days);
        ReportDayRange today = ranges.get(ranges.size() - 1);
        DashboardVO dashboardVO = reportMapper.summary(today.getStart(), today.getEnd());
        dashboardVO.setTrend(reportMapper.trend(ranges));
        dashboardVO.setHotProducts(reportMapper.hotProducts(ranges.get(0).getStart(), today.getEnd()));
        dashboardVO.setNetPaidAmount(dashboardVO.getPaidAmount() - dashboardVO.getRefundAmount());
        dashboardVO.setDemo(true);
        return dashboardVO;
    }

    /**
     * 生成按日期升序排列的 UTC 半开区间，不依赖数据库会话时区
     */
    List<ReportDayRange> dayRanges(LocalDate today, int days) {
        List<ReportDayRange> ranges = new ArrayList<>();
        for (int index = days - 1; index >= 0; index--) {
            LocalDate date = today.minusDays(index);
            ReportDayRange range = new ReportDayRange();
            range.setDate(date.toString());
            range.setStart(date.atStartOfDay(BEIJING).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
            range.setEnd(date.plusDays(1).atStartOfDay(BEIJING).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
            ranges.add(range);
        }
        return ranges;
    }
}
