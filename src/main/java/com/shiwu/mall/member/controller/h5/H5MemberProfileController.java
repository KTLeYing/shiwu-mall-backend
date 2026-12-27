package com.shiwu.mall.member.controller.h5;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.member.dto.request.MemberProfileSaveRequest;
import com.shiwu.mall.member.dto.vo.MemberMeVO;
import com.shiwu.mall.member.entity.MemberAvatar;
import com.shiwu.mall.member.service.MemberProfileService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供会话会员资料和仅本人可读取的头像
 */
@RestController
@RequestMapping("/api/h5/member/profile")
@RequiredArgsConstructor
public class H5MemberProfileController {

    private final MemberProfileService memberProfileService;

    /**
     * 从共享数据库读取最新资料
     */
    @GetMapping
    public ApiResponse<MemberMeVO> current(@AuthenticationPrincipal SessionPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(memberProfileService.getCurrent(principal.getId()), RequestIdFilter.getRequestId(request));
    }

    /**
     * 统一保存本人昵称、头像及联系资料并校验各自版本
     */
    @PostMapping(value = "/save", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MemberMeVO> save(@AuthenticationPrincipal SessionPrincipal principal,
            @Valid @ModelAttribute MemberProfileSaveRequest input, HttpServletRequest request) {
        return ApiResponse.success(memberProfileService.save(principal.getId(), input), RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回本人当前头像并禁止缓存
     */
    @GetMapping("/avatar")
    public ResponseEntity<byte[]> avatar(@AuthenticationPrincipal SessionPrincipal principal) {
        MemberAvatar memberAvatar = memberProfileService.avatar(principal.getId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(memberAvatar.getContentType())).body(memberAvatar.getContent());
    }
}
