package com.shiwu.mall.operations.controller.admin;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.operations.dto.request.TopicDeleteRequest;
import com.shiwu.mall.operations.dto.request.TopicSaveRequest;
import com.shiwu.mall.operations.dto.vo.TopicOptionsVO;
import com.shiwu.mall.operations.dto.vo.TopicProductVO;
import com.shiwu.mall.operations.dto.vo.TopicVO;
import com.shiwu.mall.operations.service.TopicService;
import com.shiwu.mall.product.dto.vo.ImageVO;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.service.ProductImageService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 提供独立专题读写权限的运营入口
 */
@RestController
@RequestMapping("/api/admin/operations/topic")
@RequiredArgsConstructor
public class AdminTopicController {

    private final TopicService topicService;
    private final ProductImageService productImageService;

    /**
     * 返回专题状态选项
     */
    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('operations:topic:read','operations:topic:write')")
    public ApiResponse<TopicOptionsVO> options(HttpServletRequest request) {
        return ApiResponse.success(topicService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回有界专题列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasAuthority('operations:topic:read')")
    public ApiResponse<List<TopicVO>> list(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status, HttpServletRequest request) {
        return ApiResponse.success(topicService.list(keyword, status), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回编辑详情与旧关联项
     */
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAuthority('operations:topic:read')")
    public ApiResponse<TopicVO> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(topicService.detail(id), RequestIdFilter.getRequestId(request));
    }

    /**
     * 提供无需商品管理权限的选品投影
     */
    @GetMapping("/product-options")
    @PreAuthorize("hasAnyAuthority('operations:topic:read','operations:topic:write')")
    public ApiResponse<List<TopicProductVO>> productOptions(@RequestParam(required = false) String keyword, HttpServletRequest request) {
        return ApiResponse.success(topicService.productOptions(keyword), RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存专题和有序商品集合
     */
    @PostMapping("/save")
    @PreAuthorize("hasAuthority('operations:topic:write')")
    public ApiResponse<String> save(@Valid @RequestBody TopicSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(topicService.save(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按版本删除专题
     */
    @PostMapping("/delete")
    @PreAuthorize("hasAuthority('operations:topic:write')")
    public ApiResponse<Void> delete(@Valid @RequestBody TopicDeleteRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        topicService.delete(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 复用真实图片验证与共享持久化，返回专题独立预览地址
     */
    @PostMapping(value = "/image/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('operations:topic:write')")
    public ApiResponse<ImageVO> upload(@RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        ImageVO imageVO = productImageService.upload(file, principal.getId());
        imageVO.setUrl("/api/admin/operations/topic/image/" + imageVO.getId());
        return ApiResponse.success(imageVO, RequestIdFilter.getRequestId(request));
    }

    /**
     * 允许专题运营者独立预览上传封面
     */
    @GetMapping("/image/{imageId}")
    @PreAuthorize("hasAnyAuthority('operations:topic:read','operations:topic:write')")
    public ResponseEntity<byte[]> image(@PathVariable String imageId) {
        ProductImage image = productImageService.image(imageId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.noStore()).body(image.getContent());
    }
}
