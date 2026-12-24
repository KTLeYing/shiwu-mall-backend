package com.shiwu.mall.member.controller.admin;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.MemberOrderQueryRequest;
import com.shiwu.mall.member.dto.request.MemberQueryRequest;
import com.shiwu.mall.member.dto.request.MemberStatusRequest;
import com.shiwu.mall.member.dto.vo.MemberManagementVO;
import com.shiwu.mall.member.dto.vo.MemberPageVO;
import com.shiwu.mall.member.service.MemberManagementService;
import com.shiwu.mall.order.dto.vo.OrderPageVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 按独立权限管理会员，关联订单额外要求订单查询权限
 */
@RestController
@RequestMapping("/api/admin/member")
@RequiredArgsConstructor
public class AdminMemberController {

    private final MemberManagementService memberManagementService;

    /**
     * 分页查询会员最小信息
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('member:read')")
    public ApiResponse<MemberPageVO> page(@Valid MemberQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(memberManagementService.page(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 读取会员详情和订单统计
     */
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAuthority('member:read')")
    public ApiResponse<MemberManagementVO> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(memberManagementService.detail(id), RequestIdFilter.getRequestId(request));
    }

    /**
     * 后端固定会员后查询关联订单
     */
    @GetMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('member:read') and hasAuthority('order:read')")
    public ApiResponse<OrderPageVO> orders(@PathVariable String id, @Valid MemberOrderQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(memberManagementService.orders(id, input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按启停权限修改会员状态并使旧会话失效
     */
    @PostMapping("/change-status")
    @PreAuthorize("hasAuthority('member:status')")
    public ApiResponse<Void> changeStatus(@Valid @RequestBody MemberStatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberManagementService.changeStatus(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
