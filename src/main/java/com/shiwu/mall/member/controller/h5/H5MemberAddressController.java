package com.shiwu.mall.member.controller.h5;

import java.util.List;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.dto.request.MemberAddressVersionRequest;
import com.shiwu.mall.member.dto.vo.AddressVO;
import com.shiwu.mall.member.service.MemberAddressService;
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
 * 提供当前会员收货地址管理入口
 */
@RestController
@RequestMapping("/api/h5/member/address")
@RequiredArgsConstructor
public class H5MemberAddressController {

    private final MemberAddressService memberAddressService;

    /**
     * 返回当前会员收货地址
     */
    @GetMapping("/list")
    public ApiResponse<List<AddressVO>> list(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberAddressService.list(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存收货地址并返回地址标识
     */
    @PostMapping("/save")
    public ApiResponse<String> save(@Valid @RequestBody MemberAddressSaveRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberAddressService.save(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 设置当前会员默认收货地址
     */
    @PostMapping("/default")
    public ApiResponse<Void> makeDefault(@Valid @RequestBody MemberAddressVersionRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberAddressService.makeDefault(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 删除指定版本收货地址
     */
    @PostMapping("/delete")
    public ApiResponse<Void> delete(@Valid @RequestBody MemberAddressVersionRequest input,
            @AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        memberAddressService.delete(principal.getId(), input);
        return ApiResponse.success(null, RequestIdFilter.getRequestId(request));
    }
}
