package com.shiwu.mall.common.web;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

/**
 * 统一打印接口请求和响应，控制正文大小并对敏感字段脱敏
 */
@Slf4j
public class HttpAccessLogFilter extends OncePerRequestFilter {

    private static final String STATE_ATTRIBUTE = HttpAccessLogFilter.class.getName() + ".state";

    private final HttpLogSanitizer httpLogSanitizer;

    private final int maxBodyBytes;

    /**
     * 设置日志脱敏工具和正文上限
     */
    public HttpAccessLogFilter(HttpLogSanitizer httpLogSanitizer, int maxBodyBytes) {
        if (maxBodyBytes < 1 || maxBodyBytes > 65536) {
            throw new IllegalArgumentException("接口日志正文上限必须在 1 到 65536 字节之间");
        }
        this.httpLogSanitizer = httpLogSanitizer;
        this.maxBodyBytes = maxBodyBytes;
    }

    /**
     * 在请求处理后记录缓存正文，并在完成响应时记录最终结果
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        LogState state = getState(request);
        BoundedResponseWrapper wrappedResponse = new BoundedResponseWrapper(response, maxBodyBytes);
        try {
            HttpServletRequest chainRequest = request.getDispatcherType() == DispatcherType.ERROR
                    ? request : state.request;
            chain.doFilter(chainRequest, wrappedResponse);
        } finally {
            try {
                writeLogs(state, wrappedResponse);
            } catch (Exception exception) {
                log.warn("[接口日志处理]日志记录失败, method={}, path={}, exceptionType={}",
                        state.method, state.path, exception.getClass().getSimpleName());
            }
        }
    }

    /**
     * 记录错误转发生成的最终响应
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * 兼容容器在同一过滤链内进行错误转发
     */
    @Override
    protected void doFilterNestedErrorDispatch(HttpServletRequest request, HttpServletResponse response,
                                               FilterChain chain) throws ServletException, IOException {
        doFilterInternal(request, response, chain);
    }

    /**
     * 创建或复用原始请求的日志状态
     */
    private LogState getState(HttpServletRequest request) {
        Object existing = request.getAttribute(STATE_ATTRIBUTE);
        if (existing instanceof LogState state) {
            return state;
        }
        LogState state = new LogState(new CachedRequest(request, maxBodyBytes),
                httpLogSanitizer.singleLine(request.getMethod()), httpLogSanitizer.singleLine(request.getRequestURI()),
                httpLogSanitizer.sanitizeQuery(request.getQueryString(), maxBodyBytes));
        request.setAttribute(STATE_ATTRIBUTE, state);
        return state;
    }

    /**
     * 每个请求只打印一次请求日志和一次最终响应日志
     */
    private void writeLogs(LogState state, BoundedResponseWrapper response) {
        String requestId = RequestIdFilter.getRequestId(state.request);
        if (!state.requestLogged) {
            state.requestLogged = true;
            boolean securityRequest = state.path.startsWith(state.request.getContextPath() + "/api/h5/member/security/");
            String requestBody = securityRequest ? "[账号安全正文已省略]"
                    : httpLogSanitizer.sanitizeBody(state.request.getContentAsByteArray(),
                            state.request.getContentType(), state.request.overflow);
            log.info("[接口请求处理]接收请求, method={}, path={}, query={}, body={}, requestId={}",
                    state.method, state.path, securityRequest ? "[账号安全参数已省略]" : state.query, requestBody, requestId);
        }
        if (state.responseLogged || response.isErrorSent()) {
            return;
        }
        response.flushWriter();
        state.responseLogged = true;
        String responseBody;
        if ("GET".equals(state.method)
                && (state.request.getContextPath() + "/api/admin/order/export").equals(state.path)) {
            responseBody = "[订单导出响应正文已省略]";
        } else if (state.request.isAsyncStarted()) {
            responseBody = "[异步响应正文已省略]";
        } else {
            responseBody = httpLogSanitizer.sanitizeBody(response.getCapturedBody(),
                    response.getContentType(), response.isOverflow());
        }
        long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - state.startedAt);
        log.info("[接口请求处理]请求处理完成, method={}, path={}, status={}, costMs={}, body={}, requestId={}",
                state.method, state.path, response.getStatus(), costMs, responseBody, requestId);
    }

    /**
     * 保留有限的请求正文，并标记缓存溢出
     */
    private static class CachedRequest extends ContentCachingRequestWrapper {

        private boolean overflow;

        /**
         * 设置请求正文的最大缓存字节数
         */
        CachedRequest(HttpServletRequest request, int limit) {
            super(request, limit);
        }

        /**
         * 标记正文超过限制，禁止将不完整 JSON 写入日志
         */
        @Override
        protected void handleContentOverflow(int limit) {
            overflow = true;
        }
    }

    /**
     * 保存同一请求及错误转发共同使用的日志状态
     */
    private static class LogState {

        private final CachedRequest request;

        private final String method;

        private final String path;

        private final String query;

        private final long startedAt = System.nanoTime();

        private boolean requestLogged;

        private boolean responseLogged;

        /**
         * 保存原始请求路径与已脱敏查询参数
         */
        LogState(CachedRequest request, String method, String path, String query) {
            this.request = request;
            this.method = method;
            this.path = path;
            this.query = query;
        }
    }
}
