package com.shiwu.mall.review.controller.h5;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.review.dto.request.PublicReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewSubmitRequest;
import com.shiwu.mall.review.dto.vo.PublicReviewPageVO;
import com.shiwu.mall.review.dto.vo.ReviewEligibleItemVO;
import com.shiwu.mall.review.dto.vo.ReviewPageVO;
import com.shiwu.mall.review.service.ReviewService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会员评价及公开商品评价协议入口
 */
@RestController
@RequestMapping("/api/h5/review")
@RequiredArgsConstructor
public class H5ReviewController {

    private final ReviewService reviewService;

    /**
     * 查询本人已完成订单评价资格
     */
    @GetMapping("/eligible/{orderId}")
    public ApiResponse<List<ReviewEligibleItemVO>> eligible(@PathVariable String orderId,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(reviewService.eligible(principal.getId(), orderId), RequestIdFilter.getRequestId(request));
    }

    /**
     * 提交评价，仅使用会话会员归属
     */
    @PostMapping("/submit")
    public ApiResponse<String> submit(@Valid @RequestBody ReviewSubmitRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(reviewService.submit(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 本人全部历史评价分页
     */
    @GetMapping("/mine")
    public ApiResponse<ReviewPageVO> mine(@Valid ReviewQueryRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(reviewService.mine(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 公开评价默认每页五条并返回实时评分聚合
     */
    @GetMapping("/product/{productId}")
    public ApiResponse<PublicReviewPageVO> product(@PathVariable String productId,
            @Valid PublicReviewQueryRequest input,
            HttpServletRequest request) {
        return ApiResponse.success(reviewService.product(productId, input), RequestIdFilter.getRequestId(request));
    }
}
