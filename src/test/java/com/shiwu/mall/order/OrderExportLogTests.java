package com.shiwu.mall.order;

import java.util.List;

import com.shiwu.mall.common.web.HttpAccessLogFilter;
import com.shiwu.mall.common.web.HttpLogSanitizer;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 导出响应日志省略正文，真实 CSV 下载内容保持完整
 */
class OrderExportLogTests {

    /**
     * 小文件、大文件和上下文路径均不将 CSV 正文写入统一访问日志
     */
    @Test
    void exportBodyIsNeverLoggedAndActualResponseIsPreserved() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(HttpAccessLogFilter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            for (String contextPath : List.of("", "/mall")) {
                for (String content : List.of("CSV订单内容", "CSV订单内容".repeat(3000))) {
                    MockHttpServletRequest request = new MockHttpServletRequest("GET", contextPath + "/api/admin/order/export");
                    request.setContextPath(contextPath);
                    request.setQueryString("status=COMPLETED");
                    MockHttpServletResponse response = new MockHttpServletResponse();
                    String body = "{\"code\":0,\"data\":{\"fileName\":\"orders.csv\",\"content\":\"" + content + "\"}}";
                    HttpAccessLogFilter filter = new HttpAccessLogFilter(new HttpLogSanitizer(JsonMapper.builder().build()), 4096);
                    filter.doFilter(request, response, (chainRequest, chainResponse) -> {
                        chainResponse.setContentType("application/json");
                        chainResponse.setCharacterEncoding("UTF-8");
                        chainResponse.getWriter().write(body);
                    });
                    assertThat(response.getContentAsString()).isEqualTo(body);
                }
            }
            assertThat(appender.list).extracting(event -> event.getFormattedMessage())
                    .anySatisfy(message -> assertThat(message).contains("status=COMPLETED"))
                    .anySatisfy(message -> assertThat(message).contains("订单导出响应正文已省略"))
                    .allSatisfy(message -> assertThat(message).doesNotContain("CSV订单内容", "orders.csv"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
