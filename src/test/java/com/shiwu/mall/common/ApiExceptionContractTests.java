package com.shiwu.mall.common;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import contract.fixture.ContractSecurityConfiguration;
import contract.fixture.ExceptionContractController;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证统一响应、整数错误码和全局异常处理
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ExceptionContractController.class, ContractSecurityConfiguration.class})
class ApiExceptionContractTests {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    /**
     * 验证直接触发的字段异常采用统一结构
     */
    @Test
    void constraintViolationUsesTheSameValidationStructure() throws Exception {
        JSONObject body = assertError(send("GET", "/__contract/constraint-violation", null), 400, 10000);
        assertThat(body.getJSONObject("data").getJSONArray("errors").getJSONObject(0).getString("field"))
                .isEqualTo("name");
    }

    /**
     * 验证返回值校验失败归类为服务端异常
     */
    @Test
    void invalidControllerReturnValueIsAServerError() throws Exception {
        assertError(send("GET", "/__contract/invalid-return", null), 200, -1);
    }

    /**
     * 验证缺少必要参数时返回参数错误
     */
    @Test
    void missingRequiredQueryParameterReturnsBadRequest() throws Exception {
        assertError(send("GET", "/__contract/quantity", null), 400, 10001);
    }

    /**
     * 验证框架异常保留状态且不泄露内部描述
     */
    @Test
    void frameworkStatusExceptionKeepsItsStatusAndHidesItsReason() throws Exception {
        HttpResponse<String> response = send("GET", "/__contract/forbidden", null);
        assertError(response, 403, 10001);
        assertThat(response.body()).doesNotContain("private-framework-detail");
    }

    /**
     * 验证方法级授权异常不会被通用异常处理器转成系统错误
     */
    @Test
    void methodAuthorizationDenialKeepsSecurityErrorCode() throws Exception {
        assertError(send("GET", "/__contract/method-denied", null), 403, 10003);
    }

    /**
     * 验证不支持的内容类型返回 HTTP 415
     */
    @Test
    void unsupportedContentTypeReturns415() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/__contract/validation"))
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("hello")).build();
        assertError(client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)),
                415, 10001);
    }

    /**
     * 验证模块状态冲突使用独立业务错误码
     */
    @Test
    void businessConflictUsesTheModuleOwnedErrorCode() throws Exception {
        JSONObject body = assertError(send("GET", "/__contract/business-conflict", null), 200, 20001);
        assertThat(body.getString("message")).isEqualTo("测试资源状态不允许此操作");
    }

    /**
     * 验证业务资源错误保留模块错误码
     */
    @Test
    void businessNotFoundUsesItsModuleCodeWithoutAnHttpStatus() throws Exception {
        assertError(send("GET", "/__contract/business-not-found", null), 200, 20000);
    }

    /**
     * 验证字段错误详情不暴露原始输入
     */
    @Test
    void invalidBodyReturnsFieldErrorsWithoutRejectedValues() throws Exception {
        HttpResponse<String> response = send("POST", "/__contract/validation", "{\"name\":\"\"}");
        JSONObject body = assertError(response, 400, 10000);
        JSONObject field = body.getJSONObject("data").getJSONArray("errors").getJSONObject(0);
        assertThat(field.getString("field")).isEqualTo("name");
        assertThat(field.getString("message")).isEqualTo("名称不能为空");
        assertThat(field.has("rejectedValue")).isFalse();
    }

    /**
     * 验证查询参数约束失败返回校验错误
     */
    @Test
    void invalidQueryConstraintReturnsValidationError() throws Exception {
        assertError(send("GET", "/__contract/quantity?quantity=0", null), 400, 10000);
    }

    /**
     * 验证查询参数类型错误返回参数错误
     */
    @Test
    void invalidQueryTypeReturnsBadRequest() throws Exception {
        assertError(send("GET", "/__contract/quantity?quantity=abc", null), 400, 10001);
    }

    /**
     * 验证无效 JSON 返回参数错误
     */
    @Test
    void malformedJsonReturnsBadRequest() throws Exception {
        assertError(send("POST", "/__contract/validation", "{not-json"), 400, 10001);
    }

    /**
     * 验证请求方法错误保留 Allow 响应头
     */
    @Test
    void methodNotAllowedKeepsAllowHeader() throws Exception {
        HttpResponse<String> response = send("POST", "/api/h5/test/hello", "{}");
        assertError(response, 405, 10001);
        assertThat(response.headers().firstValue("Allow").orElse("")).contains("GET");
    }

    /**
     * 验证未知异常使用 -1 且不泄露内部信息
     */
    @Test
    void unexpectedExceptionHidesInternalDetails() throws Exception {
        HttpResponse<String> response = send("GET", "/__contract/unexpected", null);
        assertError(response, 200, -1);
        assertThat(response.body()).doesNotContain("private-database-password", "IllegalStateException", "stackTrace");
    }

    /**
     * 验证容器错误转发使用统一响应
     */
    @Test
    void servletErrorsAlsoUseTheEnvelope() throws Exception {
        HttpResponse<String> response = send("GET", "/__contract/servlet-error", null);
        assertError(response, 404, 10001);
        assertThat(response.body()).doesNotContain("private-servlet-detail");
    }

    /**
     * 验证不存在的接口保留框架默认状态并返回通用请求错误
     */
    @Test
    void missingEndpointKeepsTheFrameworkStatus() throws Exception {
        assertError(send("GET", "/__contract/missing-endpoint", null), 404, 10001);
    }

    /**
         * 验证容器服务端错误使用 -1 并统一返回 HTTP 200
     */
    @Test
    void servletServerErrorsUseTheInternalErrorCode() throws Exception {
        HttpResponse<String> response = send("GET", "/__contract/servlet-server-error", null);
        assertError(response, 200, -1);
        assertThat(response.body()).doesNotContain("private-servlet-server-detail");
    }

    /**
     * 校验失败响应的状态、整数错误码和请求编号
     */
    private JSONObject assertError(HttpResponse<String> response, int status, int code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.get("code")).isInstanceOf(Integer.class);
        assertThat(body.getInt("code")).isEqualTo(code);
        assertThat(body.getString("message")).isNotBlank();
        assertThat(body.getString("requestId"))
                .isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
        return body;
    }

    /**
     * 发送带有超时限制的测试请求
     */
    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json");
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
