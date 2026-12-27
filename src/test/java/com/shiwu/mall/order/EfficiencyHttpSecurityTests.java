package com.shiwu.mall.order;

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
import com.shiwu.mall.inventory.exception.InventoryErrorCode;

import org.json.JSONArray;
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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 通过真实 HTTP、Cookie 和 Redis 会话验证效率功能的显式安全链登记
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/inventory_warning_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
@Sql(scripts = "/db/order_rebuy_schema.sql", config = @SqlConfig(encoding = "UTF-8"))
class EfficiencyHttpSecurityTests {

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
     * 复购必须登录并校验 CSRF，登录会员可实际成功加购且不能伪造归属
     */
    @Test
    void rebuyHttpAllowsOwnerAndEnforcesAuthenticationCsrfAndOwnership() throws Exception {
        Browser anonymous = browser();
        String anonymousCsrf = anonymous.csrf("h5");
        String missingOrder = new JSONObject().put("id", id()).put("requestKey", UUID.randomUUID().toString()).toString();
        assertCode(anonymous.raw("POST", "/api/h5/order/rebuy", missingOrder, null), 403, 10010);
        assertCode(anonymous.raw("POST", "/api/h5/order/rebuy", missingOrder, anonymousCsrf), 401, 10002);
        Browser owner = member();
        String ownerId = assertCode(owner.raw("GET", "/api/h5/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        String skuId = product();
        String orderId = id();
        jdbcTemplate.update("INSERT INTO shiwu_order_info(id,member_id,order_no,request_key,status) VALUES(?,?,?,?,'COMPLETED')",
                orderId, ownerId, "HTTP" + orderId, orderId);
        jdbcTemplate.update("INSERT INTO shiwu_order_item(id,order_id,sku_id,name,quantity) VALUES(?,?,?,'HTTP复购快照',2)", id(), orderId, skuId);
        String payload = new JSONObject().put("id", orderId).put("requestKey", UUID.randomUUID().toString()).toString();
        assertCode(owner.raw("POST", "/api/h5/order/rebuy", payload, null), 403, 10010);
        JSONObject result = assertCode(owner.raw("POST", "/api/h5/order/rebuy", payload, owner.csrf("h5")), 200, 0)
                .getJSONArray("data").getJSONObject(0);
        assertThat(result.getString("skuId")).isEqualTo(skuId);
        assertThat(result.getInt("code")).isZero();
        assertThat(result.getInt("quantity")).isEqualTo(2);
        assertCode(owner.raw("POST", "/api/h5/order/rebuy", payload, owner.csrf("h5")), 200, 0);
        assertThat(jdbcTemplate.queryForObject("SELECT quantity FROM shiwu_cart_item WHERE member_id=? AND sku_id=?", Integer.class, ownerId, skuId)).isEqualTo(2);
        Browser attacker = member();
        assertCode(attacker.raw("POST", "/api/h5/order/rebuy", new JSONObject(payload).put("memberId", ownerId).toString(), attacker.csrf("h5")), 200, 62001);
        assertCode(owner.raw("GET", "/api/h5/order/not-registered", null, null), 403, 10003);
        assertCode(owner.raw("GET", "/api/h5/order/rebuy", null, null), 403, 10003);
    }

    /**
     * 导出安全链同时要求读取与导出权限，具备两者的请求进入业务处理
     */
    @Test
    void exportHttpRequiresBothAuthoritiesAndKeepsUnknownRoutesDenied() throws Exception {
        assertCode(browser().raw("GET", "/api/admin/order/export", null, null), 401, 10002);
        for (String authority : List.of("order:read", "order:export")) {
            assertCode(admin(authority).raw("GET", "/api/admin/order/export", null, null), 403, 10003);
        }
        Browser exporter = admin("order:read", "order:export");
        JSONObject export = assertCode(exporter.raw("GET", "/api/admin/order/export?orderNo=NO_MATCH_HTTP", null, null), 200, 0).getJSONObject("data");
        assertThat(export.getString("fileName")).endsWith(".csv");
        assertThat(export.getString("content")).startsWith("\uFEFF\"订单编号\"");
        assertCode(exporter.raw("GET", "/api/admin/order/export?startTime=2026-02-01%2000:00:00&endTime=2026-01-01%2000:00:00", null, null), 200, 62000);
        assertCode(exporter.raw("GET", "/api/admin/order/not-registered", null, null), 403, 10003);
        assertCode(exporter.raw("POST", "/api/admin/order/export", "{}", exporter.csrf("admin")), 403, 10003);
    }

    /**
     * 批量商品独立要求商品写权限，库存预警独立要求预警权限
     */
    @Test
    void productBatchAndInventoryWarningHttpUseExactWriteAuthorities() throws Exception {
        String missingId = id();
        String batch = new JSONObject().put("status", "OFF_SALE").put("items", new JSONArray()
                .put(new JSONObject().put("id", missingId).put("version", 0))).toString();
        String warning = new JSONObject().put("skuId", missingId).put("threshold", 10).put("enabled", true).put("version", 0).toString();
        Browser reader = admin("product:read", "inventory:read", "inventory:write");
        String readCsrf = reader.csrf("admin");
        assertCode(reader.raw("POST", "/api/admin/product/batch-status", batch, readCsrf), 403, 10003);
        assertCode(reader.raw("POST", "/api/admin/inventory/warning/save", warning, readCsrf), 403, 10003);
        Browser writer = admin("product:write", "inventory:warning");
        assertCode(writer.raw("POST", "/api/admin/product/batch-status", batch, null), 403, 10010);
        assertCode(writer.raw("POST", "/api/admin/inventory/warning/save", warning, null), 403, 10010);
        String writeCsrf = writer.csrf("admin");
        JSONObject batchResult = assertCode(writer.raw("POST", "/api/admin/product/batch-status", batch, writeCsrf), 200, 0)
                .getJSONArray("data").getJSONObject(0);
        assertThat(batchResult.getInt("code")).isEqualTo(50000);
        assertCode(writer.raw("POST", "/api/admin/inventory/warning/save", warning, writeCsrf), 200, InventoryErrorCode.SKU_NOT_FOUND.getCode());
        assertCode(writer.raw("POST", "/api/admin/product/not-registered", batch, writeCsrf), 403, 10003);
        assertCode(writer.raw("GET", "/api/admin/inventory/warning/save", null, null), 403, 10003);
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

    private String product() {
        String categoryId = id();
        String productId = id();
        String skuId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "HTTP商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,20)", skuId, productId);
        return skuId;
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
