package com.shiwu.mall.notification.controller.h5;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.notification.dto.request.NotificationIdRequest;
import com.shiwu.mall.notification.dto.request.NotificationQueryRequest;
import com.shiwu.mall.notification.dto.vo.NotificationPageVO;
import com.shiwu.mall.notification.service.NotificationService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仅从会话确定消息归属
 */
@RestController
@RequestMapping("/api/h5/notification")
@RequiredArgsConstructor
public class H5NotificationController {

    private final NotificationService notificationService;

    /**
     * 查询本人消息分页
     */
    @GetMapping("/page")
    public ApiResponse<NotificationPageVO> page(NotificationQueryRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(notificationService.page(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询本人未读数
     */
    @GetMapping("/unread-count")
    public ApiResponse<Long> unreadCount(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(notificationService.unreadCount(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等标记单条已读
     */
    @PostMapping("/read")
    public ApiResponse<Void> read(@RequestBody NotificationIdRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        notificationService.read(principal.getId(), input.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 幂等标记本人全部已读
     */
    @PostMapping("/read-all")
    public ApiResponse<Void> readAll(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        notificationService.readAll(principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
