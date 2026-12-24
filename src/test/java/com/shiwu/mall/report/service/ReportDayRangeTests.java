package com.shiwu.mall.report.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.shiwu.mall.report.dto.ReportDayRange;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证北京自然日跨年和闰年转换为连续 UTC 半开区间
 */
class ReportDayRangeTests {

    /**
     * 北京午夜对应前一日 UTC 十六点，区间首尾没有重叠或遗漏
     */
    @Test
    void sevenDaysCrossYearAtBeijingMidnight() {
        var ranges = new ReportService(null).dayRanges(LocalDate.of(2026, 1, 2), 7);
        assertThat(ranges).hasSize(7);
        assertThat(ranges).extracting(ReportDayRange::getDate).containsExactly(
                "2025-12-27", "2025-12-28", "2025-12-29", "2025-12-30", "2025-12-31", "2026-01-01", "2026-01-02");
        assertThat(ranges.get(0).getStart()).isEqualTo(LocalDateTime.of(2025, 12, 26, 16, 0));
        assertThat(ranges.get(6).getEnd()).isEqualTo(LocalDateTime.of(2026, 1, 2, 16, 0));
        for (int index = 1; index < ranges.size(); index++) {
            assertThat(ranges.get(index).getStart()).isEqualTo(ranges.get(index - 1).getEnd());
        }
    }

    /**
     * 三十日窗口包含闰年二月二十九日
     */
    @Test
    void thirtyDaysIncludeLeapDay() {
        var ranges = new ReportService(null).dayRanges(LocalDate.of(2024, 3, 1), 30);
        assertThat(ranges).hasSize(30);
        assertThat(ranges).extracting(ReportDayRange::getDate).contains("2024-02-29");
        assertThat(ranges.get(29).getEnd()).isEqualTo(LocalDateTime.of(2024, 3, 1, 16, 0));
    }
}
