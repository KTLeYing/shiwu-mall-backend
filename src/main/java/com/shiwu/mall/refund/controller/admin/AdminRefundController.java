package com.shiwu.mall.refund.controller.admin;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.refund.dto.request.*;
import com.shiwu.mall.refund.dto.vo.*;
import com.shiwu.mall.refund.service.RefundService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 后台按权限查询与审核整单退款
 */
@RestController
@RequestMapping("/api/admin/refund")
@RequiredArgsConstructor
public class AdminRefundController {

    private final RefundService refundService;

    /**
     * 查询售后状态选项
     */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('refund:read')")
    public ApiResponse<List<RefundOptionVO>> options(HttpServletRequest request) {
        return ApiResponse.success(refundService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按订单编号和状态分页查询售后
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('refund:read')")
    public ApiResponse<RefundPageVO> page(@Valid RefundQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(refundService.page(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 审核整单退款，成功返回空业务数据
     */
    @PostMapping("/review")
    @PreAuthorize("hasAuthority('refund:review')")
    public ApiResponse<Void> review(@Valid @RequestBody RefundReviewRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        refundService.review(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
