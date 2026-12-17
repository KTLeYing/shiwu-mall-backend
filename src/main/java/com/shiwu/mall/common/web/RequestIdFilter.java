package com.shiwu.mall.common.web;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 为请求、响应和日志维护同一个请求编号
 */
@Slf4j
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";

    public static final String MDC_KEY = "requestId";

    private static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".requestId";

    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    /**
     * 设置响应头和日志上下文，并在请求结束后恢复上下文
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String requestId = getRequestId(request);
        String previous = MDC.get(MDC_KEY);
        response.setHeader(HEADER, requestId);
        MDC.put(MDC_KEY, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            if (previous == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, previous);
            }
        }
    }

    /**
     * 错误转发阶段也需要维护请求编号
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * 兼容同一请求中的嵌套错误转发
     */
    @Override
    protected void doFilterNestedErrorDispatch(HttpServletRequest request, HttpServletResponse response,
                                               FilterChain chain) throws ServletException, IOException {
        doFilterInternal(request, response, chain);
    }

    /**
     * 复用已有请求编号，或校验调用方编号后生成新编号
     */
    public static String getRequestId(HttpServletRequest request) {
        Object existing = request.getAttribute(ATTRIBUTE);
        if (existing instanceof String id) {
            return id;
        }
        String incoming = request.getHeader(HEADER);
        String id;
        if (incoming != null && SAFE_ID.matcher(incoming).matches()) {
            id = incoming;
        } else {
            id = UUID.randomUUID().toString();
            if (incoming != null) {
                log.debug("[请求编号处理]调用方编号不符合约定，已重新生成, path={}", request.getRequestURI());
            }
        }
        request.setAttribute(ATTRIBUTE, id);
        return id;
    }
}
