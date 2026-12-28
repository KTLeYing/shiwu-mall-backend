package com.shiwu.mall.search.controller.admin;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.search.dto.request.SearchHotDeleteRequest;
import com.shiwu.mall.search.dto.request.SearchHotSaveRequest;
import com.shiwu.mall.search.dto.vo.SearchHotVO;
import com.shiwu.mall.search.dto.vo.SearchOptionsVO;
import com.shiwu.mall.search.service.AdminSearchService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台搜索热词权限入口
 */
@RestController
@RequestMapping("/api/admin/search")
@RequiredArgsConstructor
public class AdminSearchController {

    private final AdminSearchService adminSearchService;

    /**
     * 查询热词状态枚举
     */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('search:read')")
    public ApiResponse<SearchOptionsVO> options(HttpServletRequest request) {
        return ApiResponse.success(adminSearchService.options(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询热词列表
     */
    @GetMapping("/hot/list")
    @PreAuthorize("hasAuthority('search:read')")
    public ApiResponse<List<SearchHotVO>> list(@RequestParam(defaultValue = "") String keyword,
            @RequestParam(required = false) Integer status, HttpServletRequest request) {
        return ApiResponse.success(adminSearchService.list(keyword, status), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按版本新增或更新热词
     */
    @PostMapping("/hot/save")
    @PreAuthorize("hasAuthority('search:write')")
    public ApiResponse<String> save(@RequestBody SearchHotSaveRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(adminSearchService.save(input, principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 按版本删除热词
     */
    @PostMapping("/hot/delete")
    @PreAuthorize("hasAuthority('search:write')")
    public ApiResponse<Void> delete(@RequestBody SearchHotDeleteRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        adminSearchService.delete(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
