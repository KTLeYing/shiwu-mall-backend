package com.shiwu.mall.product.controller.admin;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.product.dto.request.*;
import com.shiwu.mall.product.dto.vo.*;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.service.ProductImageService;
import com.shiwu.mall.product.service.ProductService;
import com.shiwu.mall.product.service.ProductBatchService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 提供按动作权限隔离的后台商品管理接口
 */
@RestController
@RequestMapping("/api/admin/product")
@RequiredArgsConstructor
public class AdminProductController {

    private final ProductService productService;

    private final ProductImageService productImageService;
    private final ProductBatchService productBatchService;

    /**
     * 批量修改商品状态并返回逐项处理结果
     */
    @PostMapping("/batch-status")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<List<ProductBatchResultVO>> batchStatus(@Valid @RequestBody ProductBatchStatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(productBatchService.changeStatus(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询商品分类
     */
    @GetMapping("/category/list")
    @PreAuthorize("hasAnyAuthority('product:read','product:write','product:category','product:home')")
    public ApiResponse<List<CategoryVO>> categories(HttpServletRequest request) {
        return ApiResponse.success(productService.categories(false), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询商品状态枚举
     */
    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('product:read','product:write','product:home')")
    public ApiResponse<List<ProductOptionVO>> options(HttpServletRequest request) {
        return ApiResponse.success(productService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 分页查询后台商品
     */
    @GetMapping("/page")
    @PreAuthorize("hasAnyAuthority('product:read','product:home')")
    public ApiResponse<ProductPageVO> page(@Valid ProductQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(productService.page(input, false), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询商品详情和图片顺序
     */
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAnyAuthority('product:read','product:write')")
    public ApiResponse<ProductVO> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(productService.detail(id, false), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询首页轮播图
     */
    @GetMapping("/banner/list")
    @PreAuthorize("hasAuthority('product:home')")
    public ApiResponse<List<BannerVO>> banners(HttpServletRequest request) {
        return ApiResponse.success(productService.banners(false), RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存商品分类
     */
    @PostMapping("/category/save")
    @PreAuthorize("hasAuthority('product:category')")
    public ApiResponse<String> saveCategory(@Valid @RequestBody CategorySaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(productService.saveCategory(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 删除未使用分类
     */
    @PostMapping("/category/delete")
    @PreAuthorize("hasAuthority('product:category')")
    public ApiResponse<Void> deleteCategory(@Valid @RequestBody ResourceDeleteRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        productService.deleteCategory(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存商品和默认 SKU
     */
    @PostMapping("/save")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<String> save(@Valid @RequestBody ProductSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(productService.save(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 修改商品上下架状态
     */
    @PostMapping("/change-status")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<Void> changeStatus(@Valid @RequestBody ProductStatusRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        productService.changeStatus(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 删除已下架商品
     */
    @PostMapping("/delete")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<Void> delete(@Valid @RequestBody ResourceDeleteRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        productService.delete(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存首页轮播配置
     */
    @PostMapping("/banner/save")
    @PreAuthorize("hasAuthority('product:home')")
    public ApiResponse<String> saveBanner(@Valid @RequestBody BannerSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(productService.saveBanner(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 删除首页轮播配置
     */
    @PostMapping("/banner/delete")
    @PreAuthorize("hasAuthority('product:home')")
    public ApiResponse<Void> deleteBanner(@Valid @RequestBody ResourceDeleteRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        productService.deleteBanner(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 上传单张商品或轮播图片，复用会话与 CSRF 防护
     */
    @PostMapping(value = "/image/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('product:write','product:home')")
    public ApiResponse<ImageVO> upload(@RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(productImageService.upload(file, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 允许有商品相关权限的管理员预览尚未发布的图片
     */
    @GetMapping("/image/{id}")
    @PreAuthorize("hasAnyAuthority('product:read','product:write','product:home')")
    public ResponseEntity<byte[]> image(@PathVariable String id) {
        ProductImage image = productImageService.image(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.noStore()).body(image.getContent());
    }
}
