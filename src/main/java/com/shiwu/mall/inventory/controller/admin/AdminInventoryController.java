package com.shiwu.mall.inventory.controller.admin;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.inventory.dto.request.*;
import com.shiwu.mall.inventory.dto.vo.*;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.inventory.service.InventoryWarningService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 后台库存查询流水与人工调整接口
 */
@RestController
@RequestMapping("/api/admin/inventory")
@RequiredArgsConstructor
public class AdminInventoryController {

    private final InventoryService inventoryService;
    private final InventoryWarningService inventoryWarningService;

    /**
     * 按版本保存库存预警配置
     */
    @PostMapping("/warning/save")
    @PreAuthorize("hasAuthority('inventory:warning')")
    public ApiResponse<Void> saveWarning(@Valid @RequestBody InventoryWarningRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        inventoryWarningService.save(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询库存分页
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<InventoryPageVO> page(@Valid InventoryQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(inventoryService.page(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 查询库存流水
     */
    @GetMapping("/log")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<InventoryLogPageVO> log(@Valid InventoryQueryRequest input, HttpServletRequest request) {
        return ApiResponse.success(inventoryService.logs(input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 调整可用库存并记录原因
     */
    @PostMapping("/adjust")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ApiResponse<Void> adjust(@Valid @RequestBody InventoryAdjustRequest input, @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        inventoryService.adjust(input, principal.getId());
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
