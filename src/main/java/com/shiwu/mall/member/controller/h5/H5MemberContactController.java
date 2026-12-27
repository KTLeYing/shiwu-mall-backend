package com.shiwu.mall.member.controller.h5;

import java.util.List;

import com.shiwu.mall.admin.dto.vo.EnumOptionVO;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.MemberContactSaveRequest;
import com.shiwu.mall.member.dto.vo.MemberContactVO;
import com.shiwu.mall.member.service.MemberContactService;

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
 * 提供会话会员本人联系资料
 */
@RestController
@RequestMapping("/api/h5/member/contact")
@RequiredArgsConstructor
public class H5MemberContactController {

    private final MemberContactService memberContactService;

    /**
     * 查询本人联系资料
     */
    @GetMapping
    public ApiResponse<MemberContactVO> current(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberContactService.current(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 保存本人联系资料
     */
    @PostMapping("/save")
    public ApiResponse<MemberContactVO> save(@AuthenticationPrincipal SessionPrincipal principal,
            @Valid @RequestBody MemberContactSaveRequest input, HttpServletRequest request) {
        return ApiResponse.success(memberContactService.save(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 匿名读取统一性别选项
     */
    @GetMapping("/options")
    public ApiResponse<List<EnumOptionVO>> options(HttpServletRequest request) {
        return ApiResponse.success(memberContactService.options(), RequestIdFilter.getRequestId(request));
    }
}
