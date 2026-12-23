package com.shiwu.mall.cart.controller.h5;

import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.dto.request.CartIdsRequest;
import com.shiwu.mall.cart.dto.request.CartSelectRequest;
import com.shiwu.mall.cart.dto.request.CartUpdateRequest;
import com.shiwu.mall.cart.dto.vo.CartVO;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供当前登录会员的购物车接口
 */
@RestController
@RequestMapping("/api/h5/cart")
@RequiredArgsConstructor
public class H5CartController {

    private final CartService cartService;

    /**
     * 查询购物车当前商品状态与汇总
     */
    @GetMapping("/list")
    public ApiResponse<CartVO> list(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(cartService.list(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 添加商品并返回购物车条目标识
     */
    @PostMapping("/add")
    public ApiResponse<String> add(@Valid @RequestBody CartAddRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(cartService.add(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按版本修改购物车数量
     */
    @PostMapping("/update")
    public ApiResponse<Void> update(@Valid @RequestBody CartUpdateRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        cartService.update(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 批量切换选中状态
     */
    @PostMapping("/select")
    public ApiResponse<Void> select(@Valid @RequestBody CartSelectRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        cartService.select(principal.getId(), input.getIds(), input.getSelected());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 批量移除当前会员购物车商品
     */
    @PostMapping("/remove")
    public ApiResponse<Void> remove(@Valid @RequestBody CartIdsRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        cartService.remove(principal.getId(), input.getIds());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
