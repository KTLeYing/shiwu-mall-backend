package com.shiwu.mall.common;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import contract.fixture.ContractSecurityConfiguration;
import contract.fixture.ExceptionContractController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 验证统一接口日志、敏感信息脱敏与响应完整性
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ExceptionContractController.class, ContractSecurityConfiguration.class})
class HttpAccessLogTests {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();
    private final Logger logger = (Logger) LoggerFactory.getLogger("com.shiwu.mall.common.web.HttpAccessLogFilter");
    private CaptureAppender appender;

    /**
     * 仅捕获统一接口日志入口的日志
     */
    @BeforeEach
    void attachAppender() {
        appender = new CaptureAppender();
        appender.start();
        logger.addAppender(appender);
    }

    /**
     * 移除测试日志收集器
     */
    @AfterEach
    void detachAppender() {
        logger.detachAppender(appender);
        appender.stop();
    }

    /**
     * 请求与响应都需要记录，并且日志脱敏不能改变业务响应
     */
    @Test
    void requestAndResponseAreLoggedWithoutSecrets() throws Exception {
        String body = "{\"name\":\"Alice\",\"password\":\"body-secret\",\"nested\":{\"refreshToken\":\"nested-secret\"}}";
        HttpRequest request = request("/__contract/logging?token=query-secret&name=Alice")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer header-secret")
                .header("Cookie", "session=cookie-secret")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("body-secret", "nested-secret");
        String messages = completedMessages();
        assertThat(messages).contains("[接口请求处理]接收请求", "[接口请求处理]请求处理完成", "Alice", "status=200", "costMs=",
                response.headers().firstValue("X-Request-Id").orElseThrow());
        assertThat(messages).doesNotContain("body-secret", "nested-secret", "query-secret", "header-secret", "cookie-secret");
    }

    /**
     * 大正文只省略日志内容，真实响应必须保持完整
     */
    @Test
    void oversizedBodiesAreOmittedWithoutTruncatingTheActualResponse() throws Exception {
        String value = "x".repeat(6000);
        HttpResponse<String> response = client.send(request("/__contract/logging")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"value\":\"" + value + "\"}")).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.body()).contains(value);
        assertThat(completedMessages()).contains("正文超过日志上限").doesNotContain("x".repeat(100));
    }

    /**
     * 业务处理发生异常时仍需记录最终状态和响应正文
     */
    @Test
    void failedRequestsAlsoLogTheResponse() throws Exception {
        HttpResponse<String> response = client.send(request("/__contract/unexpected").GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(completedMessages()).contains("status=200", "\"code\":-1");
    }

    /**
     * Servlet 错误转发只记录一次请求和一次最终响应
     */
    @Test
    void servletErrorDispatchLogsOneFinalResponse() throws Exception {
        client.send(request("/__contract/servlet-error").GET().build(), HttpResponse.BodyHandlers.ofString());
        completedMessages();
        assertThat(appender.messages().stream().filter(line -> line.contains("[接口请求处理]接收请求"))).hasSize(1);
        assertThat(appender.messages().stream().filter(line -> line.contains("[接口请求处理]请求处理完成"))).hasSize(1);
        assertThat(String.join("\n", appender.messages())).contains("status=404", "\"code\":10001");
    }

    /**
     * 二进制响应只打印元信息，不解析下载正文
     */
    @Test
    void binaryResponsesAreNotPrintedOrModified() throws Exception {
        HttpResponse<byte[]> response = client.send(request("/__contract/binary").GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.body()).containsExactly((byte) 0, (byte) 1, (byte) 2, (byte) 3, (byte) 4);
        assertThat(completedMessages()).contains("非JSON正文已省略");
    }

    /**
     * 无法解析的正文不直接写入日志，避免敏感值泄露
     */
    @Test
    void malformedJsonDoesNotLeakItsRawBody() throws Exception {
        client.send(request("/__contract/validation").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"password\":\"malformed-secret\" broken")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(completedMessages()).contains("非标准JSON正文已省略").doesNotContain("malformed-secret");
    }

    /**
     * 创建带超时限制的测试请求
     */
    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
    }

    /**
     * 等待最终响应日志写入，避免网络完成与日志收集之间的竞争
     */
    private String completedMessages() {
        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertThat(appender.messages().stream().anyMatch(line -> line.contains("[接口请求处理]请求处理完成"))).isTrue());
        return String.join("\n", appender.messages());
    }

    /**
     * 使用线程安全集合收集接口日志
     */
    private static class CaptureAppender extends AppenderBase<ILoggingEvent> {

        private final List<String> messages = new CopyOnWriteArrayList<>();

        /**
         * 保存已完成占位符替换的日志内容
         */
        @Override
        protected void append(ILoggingEvent event) {
            messages.add(event.getFormattedMessage());
        }

        /**
         * 返回当前日志快照
         */
        List<String> messages() {
            return List.copyOf(messages);
        }
    }
}
