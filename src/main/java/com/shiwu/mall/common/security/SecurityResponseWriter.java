package com.shiwu.mall.common.security;

import java.io.IOException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 在过滤链中写入统一安全响应
 */
@Component
public class SecurityResponseWriter {

    private final ObjectMapper mapper;

    /**
     * 注入应用 JSON 编码器
     */
    public SecurityResponseWriter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 输出安全状态和请求编号
     */
    public void write(HttpServletRequest request, HttpServletResponse response, int status, ErrorCode code)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(mapper.writeValueAsString(ApiResponse.failure(code, null,
                RequestIdFilter.getRequestId(request))));
    }
}
