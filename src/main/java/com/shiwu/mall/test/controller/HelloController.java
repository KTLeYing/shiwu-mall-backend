package com.shiwu.mall.test.controller;

import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;
import com.shiwu.mall.test.dto.HelloResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供首次前后端联调使用的 Hello 接口
 */
@RestController
@RequestMapping("/api/v1/store")
public class HelloController {

    /**
     * 返回包含问候信息和请求编号的统一响应
     */
    @GetMapping(value = "/hello", produces = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<HelloResponse> hello(HttpServletRequest request) {
        return ApiResponse.success(new HelloResponse("你好，拾物商城后端！"),
                RequestIdFilter.getRequestId(request));
    }
}
