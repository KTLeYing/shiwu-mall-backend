package com.shiwu.mall.auth;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import com.shiwu.mall.common.security.LoginRateLimiter;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

/**
 * 在真实 Servlet 中注入 Redis 故障验证两层系统错误边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RedisFailureIntegrationTests {

    @LocalServerPort
    private int port;

    @MockitoSpyBean(name = "adminSessionRepository")
    private RedisIndexedSessionRepository adminSessionRepository;

    @MockitoSpyBean
    private LoginRateLimiter loginRateLimiter;

    /**
     * 会话加载失败不能退回匿名成功或重定向
     */
    @Test
    void sessionDependencyFailureIsSafeServiceUnavailable() throws Exception {
        doThrow(new RedisConnectionFailureException("private-dependency-detail")).when(adminSessionRepository).findById(anyString());
        String cookie = Base64.getEncoder().encodeToString(UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/admin/auth/me"))
                .header("Cookie", "SHIWU_ADMIN_SESSION=" + cookie).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertFailure(response);
    }

    /**
     * 登录限流存储故障不能误报账号密码错误
     */
    @Test
    void limiterDependencyFailureIsSafeServiceUnavailable() throws Exception {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
        HttpResponse<String> csrf = client.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/admin/auth/csrf")).GET().build(), HttpResponse.BodyHandlers.ofString());
        String token = new JSONObject(csrf.body()).getJSONObject("data").getString("token");
        doThrow(new RedisConnectionFailureException("private-dependency-detail")).when(loginRateLimiter).allow(anyString(), anyString(), anyString());
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/admin/auth/login"))
                .header("X-CSRF-TOKEN", token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"operator\",\"password\":\"TestOnlyPassword!23\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertFailure(response);
        for (var cookie : cookies.getCookieStore().getCookies()) {
            adminSessionRepository.deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8));
        }
    }

    /**
     * 校验故障响应不包含内部依赖描述
     */
    private void assertFailure(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(200);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).isEqualTo(-1);
        assertThat(response.body()).doesNotContain("private-dependency-detail", "Redis", "Exception");
        assertThat(body.getString("requestId")).isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
    }
}
