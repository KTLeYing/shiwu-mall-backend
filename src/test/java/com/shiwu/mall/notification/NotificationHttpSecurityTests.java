package com.shiwu.mall.notification;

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
 * 通过真实 HTTP、Cookie 和 Redis 会话验证通知联系资料安全边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.notification.enabled=true", "app.notification.worker-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/notification_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql"
})
class NotificationHttpSecurityTests {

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
     * 精确H5路由校验登录、CSRF、本人归属及未知路由默认拒绝
     */
    @Test
    void h5RoutesEnforceAuthenticationCsrfOwnershipAndMethods() throws Exception {
        Browser anonymous = browser();
        assertCode(anonymous.raw("GET", "/api/h5/member/contact/options", null, null), 200, 0);
        assertCode(anonymous.raw("GET", "/api/h5/member/contact", null, null), 401, 10002);
        assertCode(anonymous.raw("GET", "/api/h5/notification/page", null, null), 401, 10002);
        String anonymousCsrf = anonymous.csrf("h5");
        assertCode(anonymous.raw("POST", "/api/h5/notification/read-all", "{}", null), 403, 10010);
        assertCode(anonymous.raw("POST", "/api/h5/notification/read-all", "{}", anonymousCsrf), 401, 10002);
        Browser owner = member();
        Browser other = member();
        String ownerId = assertCode(owner.raw("GET", "/api/h5/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        String message = id();
        jdbcTemplate.update("INSERT INTO shiwu_notification_message(id,member_id,event_key,type,title,content) VALUES(?,?,?,'SHIPMENT','订单发货','请在站内查看')", message, ownerId, message);
        assertThat(assertCode(owner.raw("GET", "/api/h5/notification/unread-count", null, null), 200, 0).getLong("data")).isEqualTo(1);
        assertThat(assertCode(other.raw("GET", "/api/h5/notification/page?memberId=" + ownerId, null, null), 200, 0).getJSONObject("data").getLong("total")).isZero();
        String input = new JSONObject().put("id", message).toString();
        assertCode(owner.raw("POST", "/api/h5/notification/read", input, null), 403, 10010);
        assertCode(other.raw("POST", "/api/h5/notification/read", input, other.csrf("h5")), 200, 150001);
        assertCode(owner.raw("POST", "/api/h5/notification/read", input, owner.csrf("h5")), 200, 0);
        assertCode(owner.raw("POST", "/api/h5/notification/read-all", "{}", owner.csrf("h5")), 200, 0);
        assertCode(owner.raw("GET", "/api/h5/notification/read", null, null), 403, 10003);
        assertCode(owner.raw("GET", "/api/h5/notification/not-registered", null, null), 403, 10003);
        JSONObject contact = new JSONObject().put("email", "new@example.test").put("phone", "13800138000").put("gender", "MALE").put("birthday", "2000-01-01").put("contactVersion", 0).put("emailNotificationEnabled", false);
        assertCode(owner.raw("POST", "/api/h5/member/contact/save", contact.toString(), null), 403, 10010);
        JSONObject saved = assertCode(owner.raw("POST", "/api/h5/member/contact/save", contact.toString(), owner.csrf("h5")), 200, 0).getJSONObject("data");
        assertThat(saved.getInt("contactVersion")).isEqualTo(1);
        assertThat(saved.getBoolean("emailNotificationEnabled")).isFalse();
        assertCode(owner.raw("POST", "/api/h5/member/contact/save", contact.toString(), owner.csrf("h5")), 200, 40010);
        contact.put("birthday", "1899-12-31");
        assertCode(owner.raw("POST", "/api/h5/member/contact/save", contact.toString(), owner.csrf("h5")), 400, 10000);
    }

    /**
     * 后台查询权限与重试权限必须同时成立，方法及未登记路径拒绝
     */
    @Test
    void adminRetryRequiresBothPermissionsAndSafeProjection() throws Exception {
        String message = id();
        String delivery = id();
        jdbcTemplate.update("INSERT INTO shiwu_notification_message(id,member_id,event_key,type,title) VALUES(?,1,?,'SHIPMENT','订单发货')", message, message);
        jdbcTemplate.update("INSERT INTO shiwu_notification_delivery(id,message_id,recipient,status,last_error) VALUES(?,?,?,'FAILED','MailSendException')", delivery, message, "private-recipient@example.test");
        String input = new JSONObject().put("id", delivery).toString();
        Browser retryOnly = admin("notification:retry");
        assertCode(retryOnly.raw("GET", "/api/admin/notification/page", null, null), 403, 10003);
        assertCode(retryOnly.raw("POST", "/api/admin/notification/retry", input, retryOnly.csrf("admin")), 403, 10003);
        Browser reader = admin("notification:read");
        HttpResponse<String> page = reader.raw("GET", "/api/admin/notification/page", null, null);
        assertCode(page, 200, 0);
        assertThat(page.body()).contains("p***@example.test", "邮件投递失败").doesNotContain("private-recipient@example.test", "leaseToken", "MailSendException");
        assertCode(reader.raw("GET", "/api/admin/notification/options", null, null), 200, 0);
        assertCode(reader.raw("POST", "/api/admin/notification/retry", input, reader.csrf("admin")), 403, 10003);
        Browser full = admin("notification:read", "notification:retry");
        assertCode(full.raw("POST", "/api/admin/notification/retry", input, null), 403, 10010);
        assertCode(full.raw("POST", "/api/admin/notification/retry", input, full.csrf("admin")), 200, 0);
        assertCode(full.raw("POST", "/api/admin/notification/retry", input, full.csrf("admin")), 200, 150002);
        assertCode(full.raw("GET", "/api/admin/notification/retry", null, null), 403, 10003);
        assertCode(full.raw("GET", "/api/admin/notification/not-registered", null, null), 403, 10003);
    }

    /**
     * 注册必填接口保持严格，不接受缺失或非法联系字段
     */
    @Test
    void registrationRequiresAllContactFields() throws Exception {
        Browser browser = browser();
        String csrf = browser.csrf("h5");
        JSONObject input = new JSONObject().put("username", "http_" + id()).put("password", UUID.randomUUID().toString());
        assertCode(browser.raw("POST", "/api/h5/auth/register", input.toString(), csrf), 400, 10000);
        input.put("email", "broken").put("phone", "123").put("gender", "OTHER").put("birthday", "2000-01-01");
        assertCode(browser.raw("POST", "/api/h5/auth/register", input.toString(), csrf), 400, 10000);
        input.put("email", "test@example.test").put("phone", "13800138000").put("gender", "UNDISCLOSED").put("birthday", "2999-01-01");
        assertCode(browser.raw("POST", "/api/h5/auth/register", input.toString(), csrf), 400, 10000);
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
