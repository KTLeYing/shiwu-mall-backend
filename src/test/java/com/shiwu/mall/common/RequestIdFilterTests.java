package com.shiwu.mall.common;

import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证请求编号过滤器的日志上下文管理
 */
class RequestIdFilterTests {

    /**
     * 清理测试线程中的日志上下文
     */
    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /**
     * 验证请求编号在处理期间可用且结束后被清理
     */
    @Test
    void requestIdIsAvailableInLogsAndRemovedAfterTheRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RequestIdFilter().doFilter(request, response, (req, res) ->
                assertThat(MDC.get("requestId")).isEqualTo(response.getHeader("X-Request-Id")));
        assertThat(MDC.get("requestId")).isNull();
    }

    /**
     * 验证异常情况下仍恢复原有日志上下文
     */
    @Test
    void previousMdcIsRestoredEvenWhenTheRequestThrows() {
        MDC.put("requestId", "outer-context");
        assertThatThrownBy(() -> new RequestIdFilter().doFilter(
                new MockHttpServletRequest(), new MockHttpServletResponse(), (req, res) -> {
                    throw new ServletException("test-only failure");
                })).isInstanceOf(ServletException.class);
        assertThat(MDC.get("requestId")).isEqualTo("outer-context");
    }
}
