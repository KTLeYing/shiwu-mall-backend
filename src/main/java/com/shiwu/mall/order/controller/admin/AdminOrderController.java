package com.shiwu.mall.order.controller.admin;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.order.dto.request.*;
import com.shiwu.mall.order.dto.vo.*;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.order.service.OrderLifecycleService;
import com.shiwu.mall.product.entity.ProductImage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 后台按权限查询和操作订单
 */
@RestController
@RequestMapping("/api/admin/order")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('order:read')")
public class AdminOrderController {

    private final OrderService orderService;
    private final OrderLifecycleService orderLifecycleService;

    /**
     * 查询订单状态选项
     */
    @GetMapping("/options")
    public ApiResponse<List<OrderOptionVO>> options(HttpServletRequest request) {
        return ApiResponse.success(orderService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 分页查询订单
     */
    @GetMapping("/page")
    public ApiResponse<OrderPageVO> page(@Valid OrderQueryRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(orderService.page(null, input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 读取订单与快照详情
     */
    @GetMapping("/detail/{id}")
    public ApiResponse<OrderVO> detail(@PathVariable String id, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(orderService.detail(null, id), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按订单行读取历史图片
     */
    @GetMapping("/image/{itemId}")
    public ResponseEntity<byte[]> image(@PathVariable String itemId, @AuthenticationPrincipal SessionPrincipal principal) {
        ProductImage image = orderService.image(null, itemId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType())).cacheControl(CacheControl.noStore()).body(image.getContent());
    }

    /**
     * 持有发货权限的管理员填写物流并推进订单履约
     */
    @PostMapping("/ship")
    @PreAuthorize("hasAuthority('order:ship')")
    public ApiResponse<Void> ship(@Valid @RequestBody OrderShipRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        orderLifecycleService.ship(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
