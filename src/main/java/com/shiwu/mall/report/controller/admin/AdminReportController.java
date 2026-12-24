package com.shiwu.mall.report.controller.admin;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.report.dto.vo.DashboardVO;
import com.shiwu.mall.report.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 按工作台权限读取真实运营统计
 */
@RestController
@RequestMapping("/api/admin/report")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('workbench:read')")
public class AdminReportController {

    private final ReportService reportService;

    /**
     * 查询七日或三十日运营看板
     */
    @GetMapping("/dashboard")
    public ApiResponse<DashboardVO> dashboard(@RequestParam(defaultValue = "7") @Pattern(regexp = "7|30", message = "仅支持7天或30天") String days,
            HttpServletRequest request) {
        return ApiResponse.success(reportService.dashboard(Integer.parseInt(days)), RequestIdFilter.getRequestId(request));
    }
}
