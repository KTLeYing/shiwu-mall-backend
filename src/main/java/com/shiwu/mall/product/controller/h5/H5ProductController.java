package com.shiwu.mall.product.controller.h5;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.product.dto.request.ProductQueryRequest;
import com.shiwu.mall.product.dto.vo.*;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.service.ProductImageService;
import com.shiwu.mall.product.service.ProductService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 为访客提供已发布商品、分类和首页运营数据
 */
@RestController
@RequestMapping("/api/h5/product")
@RequiredArgsConstructor
public class H5ProductController {

    private final ProductService productService;

    private final ProductImageService productImageService;

    /**
     * 查询启用且父级可见的分类
     */
    @GetMapping("/category/list")
    public ApiResponse<List<CategoryVO>> categories(HttpServletRequest request) {
        return ApiResponse.success(productService.categories(true), RequestIdFilter.getRequestId(request));
    }

    /**
     * 分页搜索已上架商品
     */
    @GetMapping("/page")
    public ApiResponse<ProductPageVO> page(@Valid ProductQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(productService.page(input, true), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询已上架商品和多图详情
     */
    @GetMapping("/detail/{id}")
    public ApiResponse<ProductVO> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(productService.detail(id, true), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询首页启用轮播图
     */
    @GetMapping("/banner/list")
    public ApiResponse<List<BannerVO>> banners(HttpServletRequest request) {
        return ApiResponse.success(productService.banners(true), RequestIdFilter.getRequestId(request));
    }

    /**
     * 只提供被可见商品或启用轮播引用的图片
     */
    @GetMapping("/image/{id}")
    public ResponseEntity<byte[]> image(@PathVariable String id) {
        productService.requirePublicImage(id);
        ProductImage image = productImageService.image(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.noStore()).body(image.getContent());
    }
}
