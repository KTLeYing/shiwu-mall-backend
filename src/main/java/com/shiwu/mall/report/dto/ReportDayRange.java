package com.shiwu.mall.report.dto;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 将北京自然日转换为数据库 UTC 半开查询区间
 */
@Data
public class ReportDayRange {

    /**
     * 北京日期，格式为 yyyy-MM-dd
     */
    private String date;

    /**
     * UTC 起点，包含此时刻
     */
    private LocalDateTime start;

    /**
     * UTC 终点，不包含此时刻
     */
    private LocalDateTime end;
}
