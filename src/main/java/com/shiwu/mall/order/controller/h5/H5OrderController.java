package com.shiwu.mall.order.controller.h5;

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
 * 当前会员查询和操作订单
 */
@RestController
@RequestMapping("/api/h5/order")
@RequiredArgsConstructor
public class H5OrderController {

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
        return ApiResponse.success(orderService.page(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 读取订单与快照详情
     */
    @GetMapping("/detail/{id}")
    public ApiResponse<OrderVO> detail(@PathVariable String id, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(orderService.detail(principal.getId(), id), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按订单行读取历史图片
     */
    @GetMapping("/image/{itemId}")
    public ResponseEntity<byte[]> image(@PathVariable String itemId, @AuthenticationPrincipal SessionPrincipal principal) {
        ProductImage image = orderService.image(principal.getId(), itemId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType())).cacheControl(CacheControl.noStore()).body(image.getContent());
    }

    /**
     * 重新计算结算金额
     */
    @PostMapping("/preview")
    public ApiResponse<OrderPreviewVO> preview(@Valid @RequestBody OrderCheckoutRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(orderService.preview(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 创建当前会员订单
     */
    @PostMapping("/create")
    public ApiResponse<String> create(@Valid @RequestBody OrderCheckoutRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(orderService.create(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 取消自有待支付订单
     */
    @PostMapping("/cancel")
    public ApiResponse<Void> cancel(@Valid @RequestBody OrderIdRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        orderService.cancel(principal.getId(), input.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 当前会员确认自有已发货订单收货
     */
    @PostMapping("/receive")
    public ApiResponse<Void> receive(@Valid @RequestBody OrderIdRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        orderLifecycleService.receive(principal.getId(), input.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
