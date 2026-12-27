package com.shiwu.mall.notification.controller.admin;

import java.util.List;
import java.util.Map;

import com.shiwu.mall.admin.dto.vo.EnumOptionVO;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.notification.dto.request.NotificationIdRequest;
import com.shiwu.mall.notification.dto.request.NotificationQueryRequest;
import com.shiwu.mall.notification.dto.vo.AdminNotificationPageVO;
import com.shiwu.mall.notification.service.NotificationService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台仅查询脱敏投递记录及受限重试
 */
@RestController
@RequestMapping("/api/admin/notification")
@RequiredArgsConstructor
public class AdminNotificationController {

    private final NotificationService notificationService;

    /**
     * 读取类型和投递状态选项
     */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('notification:read')")
    public ApiResponse<Map<String, List<EnumOptionVO>>> options(HttpServletRequest request) {
        return ApiResponse.success(notificationService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询脱敏任务分页
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('notification:read')")
    public ApiResponse<AdminNotificationPageVO> page(NotificationQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(notificationService.adminPage(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 仅失败任务允许重试
     */
    @PostMapping("/retry")
    @PreAuthorize("hasAuthority('notification:read') and hasAuthority('notification:retry')")
    public ApiResponse<Void> retry(@RequestBody NotificationIdRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        notificationService.retry(input.getId(), principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
