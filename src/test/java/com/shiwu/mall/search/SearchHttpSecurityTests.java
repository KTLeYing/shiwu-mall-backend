package com.shiwu.mall.search;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 通过真实 HTTP、Cookie 和 Redis 会话验证搜索安全边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.notification.enabled=true", "app.notification.worker-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/search_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/search_init.sql"
})
class SearchHttpSecurityTests {

    @LocalServerPort
    private int port;
    /**
     * 仅构造独立账号权限和业务快照夹具
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    @Qualifier("h5SessionRepository")
    private RedisIndexedSessionRepository h5SessionRepository;
    @Autowired
    @Qualifier("adminSessionRepository")
    private RedisIndexedSessionRepository adminSessionRepository;

    private final List<Browser> browsers = new ArrayList<>();

    /**
     * 仅清理本测试创建的双端会话
     */
    @AfterEach
    void deleteOwnedSessions() {
        for (Browser browser : browsers) {
            browser.cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> ("SHIWU_H5_SESSION".equals(cookie.getName()) || "SHIWU_ADMIN_SESSION".equals(cookie.getName()))
                            && !cookie.getValue().isBlank())
                    .forEach(cookie -> ("SHIWU_H5_SESSION".equals(cookie.getName()) ? h5SessionRepository : adminSessionRepository)
                            .deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
        }
    }

    /**
     * 公开路由、会话隔离、CSRF 和未登记路径均通过真实请求验证
     */
    @Test
    void h5SearchSecurityAndOwnership() throws Exception {
        Browser anonymous = browser();
        assertCode(anonymous.raw("GET", "/api/h5/search/suggest?keyword=test", null, null), 200, 0);
        assertCode(anonymous.raw("GET", "/api/h5/search/hot", null, null), 200, 0);
        assertCode(anonymous.raw("GET", "/api/h5/search/history", null, null), 401, 10002);
        assertCode(anonymous.raw("POST", "/api/h5/search/history/save", "{\"keyword\":\"test\"}", null), 403, 10010);
        assertCode(anonymous.raw("POST", "/api/h5/search/history/save", "{\"keyword\":\"test\"}", anonymous.csrf("h5")), 401, 10002);
        Browser owner = member();
        Browser other = member();
        assertCode(owner.raw("POST", "/api/h5/search/history/save", "{\"keyword\":\"HELLO  World\"}", owner.csrf("h5")), 200, 0);
        String record = assertCode(owner.raw("GET", "/api/h5/search/history", null, null), 200, 0).getJSONArray("data").getJSONObject(0).getString("id");
        assertThat(assertCode(other.raw("GET", "/api/h5/search/history?memberId=1", null, null), 200, 0).getJSONArray("data").length()).isZero();
        assertCode(other.raw("POST", "/api/h5/search/history/remove", new JSONObject().put("id", record).toString(), other.csrf("h5")), 200, 0);
        assertThat(assertCode(owner.raw("GET", "/api/h5/search/history", null, null), 200, 0).getJSONArray("data").length()).isEqualTo(1);
        assertCode(owner.raw("POST", "/api/h5/search/history/clear", "{}", null), 403, 10010);
        assertCode(owner.raw("POST", "/api/h5/search/history/clear", "{}", owner.csrf("h5")), 200, 0);
        assertCode(owner.raw("GET", "/api/h5/search/history/save", null, null), 403, 10003);
        assertCode(owner.raw("GET", "/api/h5/search/not-registered", null, null), 403, 10003);
    }

    /**
     * 后台每个路径独立验证查询写权限和 CSRF
     */
    @Test
    void adminSearchPermissionsCsrfAndUnknownPaths() throws Exception {
        Browser anonymous = browser();
        assertCode(anonymous.raw("GET", "/api/admin/search/hot/list", null, null), 401, 10002);
        Browser reader = admin("search:read");
        assertCode(reader.raw("GET", "/api/admin/search/options", null, null), 200, 0);
        assertCode(reader.raw("GET", "/api/admin/search/hot/list", null, null), 200, 0);
        String input = new JSONObject().put("keyword", id()).put("status", 1).put("sortOrder", 0).toString();
        assertCode(reader.raw("POST", "/api/admin/search/hot/save", input, reader.csrf("admin")), 403, 10003);
        Browser writer = admin("search:write");
        assertCode(writer.raw("GET", "/api/admin/search/options", null, null), 403, 10003);
        assertCode(writer.raw("POST", "/api/admin/search/hot/save", input, null), 403, 10010);
        String hotId = assertCode(writer.raw("POST", "/api/admin/search/hot/save", input, writer.csrf("admin")), 200, 0).getString("data");
        String deletion = new JSONObject().put("id", hotId).put("version", 0).toString();
        assertCode(reader.raw("POST", "/api/admin/search/hot/delete", deletion, reader.csrf("admin")), 403, 10003);
        assertCode(writer.raw("POST", "/api/admin/search/hot/delete", deletion, null), 403, 10010);
        assertCode(writer.raw("POST", "/api/admin/search/hot/delete", deletion, writer.csrf("admin")), 200, 0);
        assertCode(writer.raw("GET", "/api/admin/search/hot/save", null, null), 403, 10003);
        assertCode(writer.raw("GET", "/api/admin/search/not-registered", null, null), 403, 10003);
    }

    private Browser member() throws Exception {
        Browser browser = browser();
        String csrf = browser.csrf("h5");
        String credentials = new JSONObject().put("username", "http_" + id()).put("password", UUID.randomUUID().toString()).put("nickname", "HTTP会员").put("email", "fixture@example.test").put("phone", "13800138000").put("gender", "UNDISCLOSED").put("birthday", "2000-01-01").toString();
        assertCode(browser.raw("POST", "/api/h5/auth/register", credentials, csrf), 200, 0);
        assertCode(browser.raw("POST", "/api/h5/auth/login", credentials, csrf), 200, 0);
        return browser;
    }

    private Browser admin(String... authorities) throws Exception {
        String adminId = id();
        String roleId = id();
        String username = "http_" + adminId;
        String password = UUID.randomUUID().toString();
        jdbcTemplate.update("INSERT INTO shiwu_admin_user(id,username,password_hash,display_name) VALUES(?,?,?,'HTTP权限测试')",
                adminId, username, passwordEncoder.encode(password));
        jdbcTemplate.update("INSERT INTO shiwu_admin_role(id,code,name) VALUES(?,?,'HTTP独立权限角色')", roleId, "HTTP_" + roleId);
        jdbcTemplate.update("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(?,?,?)", id(), adminId, roleId);
        for (String authority : authorities) {
            List<String> permissionIds = jdbcTemplate.queryForList("SELECT id FROM shiwu_admin_permission WHERE code=?", String.class, authority);
            String permissionId;
            if (permissionIds.isEmpty()) {
                permissionId = id();
                jdbcTemplate.update("INSERT INTO shiwu_admin_permission(id,code,name,module) VALUES(?,?,'HTTP测试权限','ORDER')", permissionId, authority);
            } else {
                permissionId = permissionIds.get(0);
            }
            jdbcTemplate.update("INSERT INTO shiwu_admin_role_permission(id,role_id,permission_id) VALUES(?,?,?)", id(), roleId, permissionId);
        }
        Browser browser = browser();
        assertCode(browser.raw("POST", "/api/admin/auth/login", new JSONObject().put("username", username).put("password", password).toString(), browser.csrf("admin")), 200, 0);
        return browser;
    }

    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private JSONObject assertCode(HttpResponse<String> response, int status, int code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).isEqualTo(code);
        return body;
    }

    /**
     * 使用真实 Cookie 和 CSRF 令牌发起 HTTP 请求
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        private String csrf(String realm) throws Exception {
            return assertCode(raw("GET", "/api/" + realm + "/auth/csrf", null, null), 200, 0).getJSONObject("data").getString("token");
        }

        private HttpResponse<String> raw(String method, String path, String body, String token) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(20));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (token != null) {
                request.header("X-CSRF-TOKEN", token);
            }
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
    }
}
