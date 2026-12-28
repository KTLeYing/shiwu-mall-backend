package com.shiwu.mall.operations.controller.h5;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.operations.dto.vo.TopicDetailVO;
import com.shiwu.mall.operations.dto.vo.TopicSummaryVO;
import com.shiwu.mall.operations.service.TopicService;
import com.shiwu.mall.product.entity.ProductImage;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开当前有效专题及可见商品
 */
@RestController
@RequestMapping("/api/h5/operations/topic")
@RequiredArgsConstructor
public class H5TopicController {

    private final TopicService topicService;

    /**
     * 返回首页前六个生效专题
     */
    @GetMapping("/list")
    public ApiResponse<List<TopicSummaryVO>> list(HttpServletRequest request) {
        return ApiResponse.success(topicService.publicList(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回专题与当前可售商品
     */
    @GetMapping("/detail/{id}")
    public ApiResponse<TopicDetailVO> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(topicService.publicDetail(id), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按专题ID验证有效期后读取封面
     */
    @GetMapping("/image/{id}")
    public ResponseEntity<byte[]> image(@PathVariable String id) {
        ProductImage image = topicService.publicImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.noStore()).body(image.getContent());
    }
}
