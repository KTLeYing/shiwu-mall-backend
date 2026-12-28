package com.shiwu.mall.search.controller.h5;

import java.util.List;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.search.dto.request.SearchHistoryRemoveRequest;
import com.shiwu.mall.search.dto.request.SearchKeywordRequest;
import com.shiwu.mall.search.dto.vo.SearchKeywordVO;
import com.shiwu.mall.search.dto.vo.SearchSuggestionVO;
import com.shiwu.mall.search.service.SearchService;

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
 * H5 公开联想、热词及仅归属当前会话的搜索历史
 */
@RestController
@RequestMapping("/api/h5/search")
@RequiredArgsConstructor
public class H5SearchController {

    private final SearchService searchService;

    /**
     * 公开商品名称联想
     */
    @GetMapping("/suggest")
    public ApiResponse<List<SearchSuggestionVO>> suggest(@RequestParam(defaultValue = "") String keyword, HttpServletRequest request) {
        return ApiResponse.success(searchService.suggest(keyword), RequestIdFilter.getRequestId(request));
    }

    /**
     * 公开启用运营热词
     */
    @GetMapping("/hot")
    public ApiResponse<List<SearchKeywordVO>> hot(HttpServletRequest request) {
        return ApiResponse.success(searchService.hot(), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询本人历史
     */
    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<SearchKeywordVO>> history(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(searchService.history(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存本人搜索词
     */
    @PostMapping("/history/save")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> save(@RequestBody SearchKeywordRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        searchService.saveHistory(principal.getId(), input.getKeyword());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 移除本人历史
     */
    @PostMapping("/history/remove")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> remove(@RequestBody SearchHistoryRemoveRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        searchService.removeHistory(principal.getId(), input.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 清空本人历史
     */
    @PostMapping("/history/clear")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> clear(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        searchService.clearHistory(principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
