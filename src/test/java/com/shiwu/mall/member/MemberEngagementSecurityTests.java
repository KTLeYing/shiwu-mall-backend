package com.shiwu.mall.member;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.shiwu.mall.common.util.IdGenerator;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在真实容器和 Redis 会话中验证收藏浏览认证 CSRF 与会话归属边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/member_engagement_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class MemberEngagementSecurityTests {

    @LocalServerPort
    private int port;

    /**
     * 仅用于独立商品夹具
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("h5SessionRepository")
    private RedisIndexedSessionRepository h5SessionRepository;

    private final List<Browser> browsers = new ArrayList<>();

    /**
     * 仅清理本测试创建的 H5 会话，不影响其他测试与实际账号
     */
    @AfterEach
    void removeOwnedSessions() {
        for (Browser browser : browsers) {
            browser.cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> "SHIWU_H5_SESSION".equals(cookie.getName()) && !cookie.getValue().isBlank())
                    .forEach(cookie -> h5SessionRepository.deleteById(
                            new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
        }
    }

    /**
     * 全部读写入口需要 H5 认证，全部写入口校验 CSRF
     */
    @Test
    void allEndpointsRequireAuthenticationAndWritesRequireCsrf() throws Exception {
        Browser anonymous = browser();
        String csrf = anonymous.csrf();
        for (String path : List.of("/state/1", "/favorites", "/history")) {
            assertCode(anonymous.send("GET", path, null, null), 401, 10002);
        }
        for (String path : List.of("/favorite", "/visit", "/history/remove", "/history/clear")) {
            assertCode(anonymous.send("POST", path, "{}", null), 403, 10010);
            assertCode(anonymous.send("POST", path, "{}", csrf), 401, 10002);
        }
    }

    /**
     * 攻击者输入的会员标识不能改变归属，协议分页布尔审计时间与业务失败状态正确
     */
    @Test
    void authenticatedEndpointsUseSessionOwnerAndReturnExpectedContracts() throws Exception {
        Browser owner = registerAndLogin();
        Browser other = registerAndLogin();
        String productId = product();
        String ownerCsrf = owner.csrf();
        String otherCsrf = other.csrf();
        JSONObject me = assertCode(owner.raw("GET", "/api/h5/auth/me", null, null), 200, 0).getJSONObject("data");
        String ownerId = me.getString("id");
        String payload = new JSONObject().put("productId", productId).put("favorited", true).put("memberId", ownerId).toString();
        assertCode(other.send("POST", "/favorite", payload, otherCsrf), 200, 0);
        assertThat(assertCode(owner.send("GET", "/state/" + productId, null, null), 200, 0).getJSONObject("data").getBoolean("favorited")).isFalse();
        assertThat(assertCode(other.send("GET", "/state/" + productId, null, null), 200, 0).getJSONObject("data").getBoolean("favorited")).isTrue();
        assertCode(owner.send("POST", "/favorite", payload, null), 403, 10010);
        assertCode(owner.send("POST", "/favorite", payload, ownerCsrf), 200, 0);
        assertCode(owner.send("POST", "/favorite", payload, ownerCsrf), 200, 0);
        JSONObject favorites = assertCode(owner.send("GET", "/favorites", null, null), 200, 0).getJSONObject("data");
        assertThat(favorites.getInt("total")).isEqualTo(1);
        assertThat(favorites.getInt("page")).isEqualTo(1);
        assertThat(favorites.getInt("pageSize")).isEqualTo(10);
        JSONObject item = favorites.getJSONArray("records").getJSONObject(0);
        assertThat(item.get("productId")).isInstanceOf(String.class).isEqualTo(productId);
        assertThat(item.getInt("price")).isEqualTo(1299);
        assertThat(item.getBoolean("valid")).isTrue();
        assertThat(item.getString("invalidReason")).isEmpty();
        assertThat(item.isNull("visitedTime")).isTrue();
        assertThat(item.getString("createTime")).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");
        assertThat(item.getString("updateTime")).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");
        assertCode(owner.send("POST", "/favorite", "{\"productId\":\"" + productId + "\"}", ownerCsrf), 400, 10000);
        assertCode(owner.send("GET", "/favorites?page=0", null, null), 400, 10000);
        assertCode(owner.send("GET", "/history?pageSize=101", null, null), 400, 10000);
        assertCode(owner.send("POST", "/visit", "{\"productId\":\"1\"}", ownerCsrf), 200, 41001);
        String visit = new JSONObject().put("productId", productId).put("memberId", ownerId).toString();
        assertCode(owner.send("POST", "/visit", visit, ownerCsrf), 200, 0);
        assertCode(other.send("POST", "/history/remove", visit, otherCsrf), 200, 0);
        assertCode(other.send("POST", "/history/clear", "{}", otherCsrf), 200, 0);
        JSONObject history = assertCode(owner.send("GET", "/history", null, null), 200, 0).getJSONObject("data");
        assertThat(history.getInt("total")).isEqualTo(1);
        assertThat(history.getJSONArray("records").getJSONObject(0).getString("visitedTime")).isNotBlank();
        assertCode(owner.send("POST", "/history/remove", visit, ownerCsrf), 200, 0);
        assertCode(owner.send("POST", "/history/remove", visit, ownerCsrf), 200, 0);
        assertCode(owner.send("POST", "/history/clear", "{}", ownerCsrf), 200, 0);
        assertThat(assertCode(owner.send("GET", "/history", null, null), 200, 0).getJSONObject("data").getInt("total")).isZero();
    }

    private Browser registerAndLogin() throws Exception {
        Browser browser = browser();
        String csrf = browser.csrf();
        String credentials = new JSONObject().put("username", "eng_" + Long.toString(IdGenerator.nextId()))
                .put("password", UUID.randomUUID().toString()).put("email", "fixture@example.test").put("phone", "13800138000").put("gender", "UNDISCLOSED").put("birthday", "2000-01-01").toString();
        assertCode(browser.raw("POST", "/api/h5/auth/register", credentials, csrf), 200, 0);
        assertCode(browser.raw("POST", "/api/h5/auth/login", credentials, csrf), 200, 0);
        return browser;
    }

    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    private String product() {
        String categoryId = Long.toString(IdGenerator.nextId());
        String productId = Long.toString(IdGenerator.nextId());
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "安全测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,0)", IdGenerator.nextId(), productId);
        return productId;
    }

    private JSONObject assertCode(HttpResponse<String> httpResponse, int status, int code) throws Exception {
        assertThat(httpResponse.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(httpResponse.body());
        assertThat(body.getInt("code")).isEqualTo(code);
        return body;
    }

    /**
     * 使用真实 Cookie 上下文验证会话隔离，不手动注入认证身份
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        private String csrf() throws Exception {
            return assertCode(raw("GET", "/api/h5/auth/csrf", null, null), 200, 0).getJSONObject("data").getString("token");
        }

        private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
            return raw(method, "/api/h5/member/product" + path, body, token);
        }

        private HttpResponse<String> raw(String method, String path, String body, String token) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(15));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (token != null) {
                request.header("X-CSRF-TOKEN", token);
            }
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
