package com.shiwu.mall.common.controller;

import com.shiwu.mall.common.exception.CommonErrorCode;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 将 Servlet 错误转发转换为统一 JSON 响应
 */
@Slf4j
@RestController
public class GlobalErrorController implements ErrorController {

    /**
     * 将容器错误转换为安全的通用业务响应
     */
    @RequestMapping("${server.error.path:/error}")
    public ApiResponse<Void> error(HttpServletRequest request, HttpServletResponse response) {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        boolean serverError = response.getStatus() >= 500;
        if (serverError) {
            Object cause = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
            if (cause instanceof Throwable throwable) {
                log.error("[Servlet异常处理]请求处理失败, status={}, requestId={}",
                        response.getStatus(), RequestIdFilter.getRequestId(request), throwable);
            }
            response.setStatus(HttpStatus.OK.value());
        }
        return ApiResponse.failure(serverError ? CommonErrorCode.INTERNAL_ERROR : CommonErrorCode.REQUEST_ERROR,
                null, RequestIdFilter.getRequestId(request));
    }
}
