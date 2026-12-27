package com.shiwu.mall.review;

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
 * 真实HTTP与Redis会话验证评价认证CSRF权限和安全协议
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/review_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/review_init.sql"
})
class ReviewSecurityTests {

    @LocalServerPort
    private int port;

    /**
     * 仅构造独立订单与权限夹具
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
     * 只删除本测试创建的双端会话
     */
    @AfterEach
    void removeOwnedSessions() {
        for (Browser browser : browsers) {
            browser.cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> ("SHIWU_H5_SESSION".equals(cookie.getName()) || "SHIWU_ADMIN_SESSION".equals(cookie.getName()))
                            && !cookie.getValue().isBlank())
                    .forEach(cookie -> ("SHIWU_H5_SESSION".equals(cookie.getName()) ? h5SessionRepository : adminSessionRepository)
                            .deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
        }
    }

    /**
     * 仅公开GET无需会话，其余请求显式认证且所有写请求验证CSRF
     */
    @Test
    void endpointsEnforceAuthenticationCsrfAndExplicitPublicGet() throws Exception {
        Browser anonymous = browser();
        String h5Csrf = anonymous.csrf("h5");
        String adminCsrf = anonymous.csrf("admin");
        assertCode(anonymous.raw("GET", "/api/h5/review/product/1", null, null), 200, 50000);
        assertCode(anonymous.raw("GET", "/api/h5/review/product/1?page=0", null, null), 400, 10000);
        for (String path : List.of("/api/h5/review/eligible/1", "/api/h5/review/mine", "/api/admin/review/page", "/api/admin/review/options")) {
            assertCode(anonymous.raw("GET", path, null, null), 401, 10002);
        }
        assertCode(anonymous.raw("POST", "/api/h5/review/submit", "{}", null), 403, 10010);
        assertCode(anonymous.raw("POST", "/api/h5/review/submit", "{}", h5Csrf), 401, 10002);
        for (String path : List.of("/api/admin/review/moderate", "/api/admin/review/reply")) {
            assertCode(anonymous.raw("POST", path, "{}", null), 403, 10010);
            assertCode(anonymous.raw("POST", path, "{}", adminCsrf), 401, 10002);
        }
    }

    /**
     * 会话归属不能由正文覆盖，公开与本人投影隔离，后台权限和版本不可绕过
     */
    @Test
    void sessionOwnershipPublicFieldsAndAdminPermissionsAreEnforcedOverHttp() throws Exception {
        Browser owner = register();
        Browser attacker = register();
        String ownerId = assertCode(owner.raw("GET", "/api/h5/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        String productId = product();
        String orderId = id();
        String itemId = id();
        jdbcTemplate.update("INSERT INTO shiwu_order_info(id,member_id,order_no,status) VALUES(?,?,?,'COMPLETED')", orderId, ownerId, "REVIEWHTTP" + orderId);
        jdbcTemplate.update("INSERT INTO shiwu_order_item(id,order_id,product_id,name,sku_name) VALUES(?,?,?,?,?)", itemId, orderId, productId, "HTTP订单快照", "颜色：白色");
        JSONObject eligible = assertCode(owner.raw("GET", "/api/h5/review/eligible/" + orderId, null, null), 200, 0).getJSONArray("data").getJSONObject(0);
        assertThat(eligible.get("orderItemId")).isInstanceOf(String.class).isEqualTo(itemId);
        assertThat(eligible.getString("skuName")).isEqualTo("颜色：白色");
        assertThat(eligible.getBoolean("reviewed")).isFalse();
        assertCode(attacker.raw("GET", "/api/h5/review/eligible/" + orderId, null, null), 200, 67001);
        String payload = new JSONObject().put("orderItemId", itemId).put("rating", 5).put("content", "<b>纯文本</b>").put("memberId", ownerId).toString();
        assertCode(attacker.raw("POST", "/api/h5/review/submit", payload, attacker.csrf("h5")), 200, 67001);
        String ownerCsrf = owner.csrf("h5");
        assertCode(owner.raw("POST", "/api/h5/review/submit", payload, null), 403, 10010);
        JSONObject submitted = assertCode(owner.raw("POST", "/api/h5/review/submit", payload, ownerCsrf), 200, 0);
        assertThat(submitted.get("data")).isInstanceOf(String.class);
        String reviewId = submitted.getString("data");
        assertThat(assertCode(owner.raw("POST", "/api/h5/review/submit", payload, ownerCsrf), 200, 0).getString("data")).isEqualTo(reviewId);
        assertCode(owner.raw("POST", "/api/h5/review/submit", new JSONObject(payload).put("rating", 1.5).toString(), ownerCsrf), 400, 10001);
        assertCode(owner.raw("POST", "/api/h5/review/submit", new JSONObject(payload).put("content", " ").toString(), ownerCsrf), 400, 10000);
        JSONObject publicPage = assertCode(browser().raw("GET", "/api/h5/review/product/" + productId, null, null), 200, 0).getJSONObject("data");
        assertThat(publicPage.getInt("pageSize")).isEqualTo(5);
        JSONObject publicItem = publicPage.getJSONArray("records").getJSONObject(0);
        assertThat(keys(publicItem)).containsExactlyInAnyOrder("id", "productId", "productName", "skuName", "rating", "content", "nickname", "reply", "replyTime", "createTime", "updateTime");
        assertThat(publicItem.getString("content")).isEqualTo("<b>纯文本</b>");
        JSONObject ownItem = assertCode(owner.raw("GET", "/api/h5/review/mine", null, null), 200, 0).getJSONObject("data").getJSONArray("records").getJSONObject(0);
        assertThat(keys(ownItem)).doesNotContain("memberId", "moderationReason", "username");
        assertThat(ownItem.getString("createTime")).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");
        assertThat(assertCode(attacker.raw("GET", "/api/h5/review/mine", null, null), 200, 0).getJSONObject("data").getInt("total")).isZero();
        Browser readOnly = admin(false);
        assertCode(readOnly.raw("GET", "/api/admin/review/page", null, null), 200, 0);
        assertCode(readOnly.raw("GET", "/api/admin/review/options", null, null), 200, 0);
        String readCsrf = readOnly.csrf("admin");
        String reply = new JSONObject().put("id", reviewId).put("version", 0).put("reply", "感谢反馈").toString();
        String moderate = new JSONObject().put("id", reviewId).put("version", 0).put("status", "HIDDEN").put("reason", "管理原因").toString();
        assertCode(readOnly.raw("POST", "/api/admin/review/reply", reply, readCsrf), 403, 10003);
        assertCode(readOnly.raw("POST", "/api/admin/review/moderate", moderate, readCsrf), 403, 10003);
        Browser manager = admin(true);
        String managerCsrf = manager.csrf("admin");
        assertCode(manager.raw("POST", "/api/admin/review/reply", new JSONObject(reply).put("version", 0.5).toString(), managerCsrf), 400, 10001);
        assertCode(manager.raw("POST", "/api/admin/review/moderate", new JSONObject(moderate).put("version", 0.5).toString(), managerCsrf), 400, 10001);
        assertCode(manager.raw("POST", "/api/admin/review/reply", reply, null), 403, 10010);
        assertCode(manager.raw("POST", "/api/admin/review/moderate", moderate, null), 403, 10010);
        assertThat(assertCode(manager.raw("POST", "/api/admin/review/reply", reply, managerCsrf), 200, 0).isNull("data")).isTrue();
        assertCode(manager.raw("POST", "/api/admin/review/moderate", moderate, managerCsrf), 200, 67005);
        moderate = new JSONObject(moderate).put("version", 1).toString();
        assertThat(assertCode(manager.raw("POST", "/api/admin/review/moderate", moderate, managerCsrf), 200, 0).isNull("data")).isTrue();
        JSONObject hidden = assertCode(owner.raw("GET", "/api/h5/review/product/" + productId, null, null), 200, 0).getJSONObject("data");
        assertThat(hidden.getLong("reviewCount")).isZero();
        assertThat(hidden.getDouble("averageRating")).isZero();
        assertCode(owner.raw("GET", "/api/admin/review/page", null, null), 401, 10002);
    }

    private Browser register() throws Exception {
        Browser browser = browser();
        String token = browser.csrf("h5");
        String credentials = new JSONObject().put("username", "rev_" + id()).put("password", UUID.randomUUID().toString()).put("nickname", "隐私昵称").put("email", "fixture@example.test").put("phone", "13800138000").put("gender", "UNDISCLOSED").put("birthday", "2000-01-01").toString();
        assertCode(browser.raw("POST", "/api/h5/auth/register", credentials, token), 200, 0);
        assertCode(browser.raw("POST", "/api/h5/auth/login", credentials, token), 200, 0);
        return browser;
    }

    private Browser admin(boolean fullPermission) throws Exception {
        String adminId = id();
        String username = "rev_" + adminId;
        String password = UUID.randomUUID().toString();
        jdbcTemplate.update("INSERT INTO shiwu_admin_user(id,username,password_hash,display_name) VALUES(?,?,?,?)", adminId, username, passwordEncoder.encode(password), "评价测试管理员");
        String roleId;
        if (fullPermission) {
            roleId = "3";
        } else {
            roleId = id();
            jdbcTemplate.update("INSERT INTO shiwu_admin_role(id,code,name) VALUES(?,?,?)", roleId, "REVIEW_READ_" + roleId, "评价只读");
            jdbcTemplate.update("INSERT INTO shiwu_admin_role_permission(id,role_id,permission_id) VALUES(?,?,6701)", id(), roleId);
        }
        jdbcTemplate.update("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(?,?,?)", id(), adminId, roleId);
        Browser browser = browser();
        assertCode(browser.raw("POST", "/api/admin/auth/login", new JSONObject().put("username", username).put("password", password).toString(), browser.csrf("admin")), 200, 0);
        return browser;
    }

    private String product() {
        String categoryId = id();
        String productId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "HTTP测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,10)", id(), productId);
        return productId;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private List<String> keys(JSONObject item) throws Exception {
        List<String> keys = new ArrayList<>();
        for (int index = 0; index < item.names().length(); index++) {
            keys.add(item.names().getString(index));
        }
        return keys;
    }

    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    private JSONObject assertCode(HttpResponse<String> response, int status, int code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).isEqualTo(code);
        return body;
    }

    /**
     * 独立真实Cookie上下文，不注入认证快照
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        private String csrf(String realm) throws Exception {
            return assertCode(raw("GET", "/api/" + realm + "/auth/csrf", null, null), 200, 0).getJSONObject("data").getString("token");
        }

        private HttpResponse<String> raw(String method, String path, String body, String token) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(15));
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
