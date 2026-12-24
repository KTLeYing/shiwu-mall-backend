package com.shiwu.mall.test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import contract.fixture.ContractSecurityConfiguration;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 Hello 接口协议与请求编号
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ContractSecurityConfiguration.class)
class HelloEndpointTests {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /**
     * 验证 Hello 成功响应符合前端协议
     */
    @Test
    void helloReturnsPublicJsonResponseMatchingTheFrontendContract() throws Exception {
        HttpResponse<String> response = get("/api/h5/test/hello");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .startsWith("application/json");
        JSONObject body = new JSONObject(response.body());
        assertThat(body.get("code")).isInstanceOf(Integer.class);
        assertThat(body.getInt("code")).isZero();
        assertThat(body.getJSONObject("data").getString("message")).isEqualTo("你好，拾物商城后端！");
        assertThat(body.getString("requestId"))
                .isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
    }

    /**
     * 验证不存在的接口保留 HTTP 404 并返回通用请求错误
     */
    @Test
    void unknownApiPathReturnsNotFound() throws Exception {
        HttpResponse<String> response = get("/api/h5/test/not-found");
        assertThat(response.statusCode()).isEqualTo(404);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.get("code")).isInstanceOf(Integer.class);
        assertThat(body.getInt("code")).isEqualTo(10001);
        assertThat(body.isNull("data")).isTrue();
        assertThat(body.getString("requestId"))
                .isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
    }

    /**
     * 验证安全请求编号可以复用且不会串号
     */
    @Test
    void safeIncomingRequestIdIsReturnedAndDoesNotLeakIntoTheNextRequest() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/h5/test/hello"))
                .header("X-Request-Id", "frontend-demo-123")
                .GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.headers().firstValue("X-Request-Id")).contains("frontend-demo-123");
        assertThat(new JSONObject(response.body()).getString("requestId")).isEqualTo("frontend-demo-123");
        assertThat(get("/api/h5/test/hello").headers().firstValue("X-Request-Id").orElseThrow())
                .isNotEqualTo("frontend-demo-123");
    }

    /**
     * 验证不合规请求编号会被替换
     */
    @Test
    void invalidIncomingRequestIdIsReplaced() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/h5/test/hello"))
                .header("X-Request-Id", "x".repeat(100))
                .GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.headers().firstValue("X-Request-Id").orElse(""))
                .matches("[a-f0-9-]{36}");
    }

    /**
     * 发送 Hello 相关的 GET 请求
     */
    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
