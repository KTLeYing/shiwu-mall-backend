package com.shiwu.mall.operations;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 通过真实 HTTP、Cookie 和 Redis 会话验证专题安全边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.notification.enabled=true", "app.notification.worker-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/topic_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/topic_init.sql"
})
class TopicHttpSecurityTests {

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
     * 真实HTTP验证独立专题权限、公开入口、CSRF、图片校验和未知路由拒绝
     */
    @Test
    void independentPermissionsPublicRoutesAndCsrf() throws Exception {
        Browser anonymous = browser();
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/list", null, null), 200, 0);
        assertCode(anonymous.raw("GET", "/api/admin/operations/topic/list", null, null), 401, 10002);
        Browser reader = admin("operations:topic:read");
        Browser writer = admin("operations:topic:write");
        Browser productOnly = admin("product:write");
        assertCode(reader.raw("GET", "/api/admin/operations/topic/options", null, null), 200, 0);
        assertCode(writer.raw("GET", "/api/admin/operations/topic/options", null, null), 200, 0);
        assertCode(reader.raw("GET", "/api/admin/operations/topic/list", null, null), 200, 0);
        assertCode(writer.raw("GET", "/api/admin/operations/topic/list", null, null), 403, 10003);
        assertCode(writer.raw("GET", "/api/admin/product/page", null, null), 403, 10003);
        assertCode(productOnly.raw("GET", "/api/admin/operations/topic/list", null, null), 403, 10003);
        String category = id();
        String product = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", category, category);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", product, category, product);
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,status) VALUES(?,?,1)", id(), product);
        assertThat(assertCode(writer.raw("GET", "/api/admin/operations/topic/product-options?keyword=" + product, null, null), 200, 0)
                .getJSONArray("data").getJSONObject(0).getString("id")).isEqualTo(product);
        byte[] image = png();
        assertCode(reader.multipart(image, reader.csrf("admin")), 403, 10003);
        assertCode(writer.multipart(image, null), 403, 10010);
        JSONObject upload = assertCode(writer.multipart(image, writer.csrf("admin")), 200, 0).getJSONObject("data");
        String imageId = upload.getString("id");
        assertThat(upload.getString("url")).isEqualTo("/api/admin/operations/topic/image/" + imageId);
        assertThat(reader.raw("GET", upload.getString("url"), null, null).statusCode()).isEqualTo(200);
        assertThat(writer.raw("GET", upload.getString("url"), null, null).statusCode()).isEqualTo(200);
        assertCode(productOnly.raw("GET", upload.getString("url"), null, null), 403, 10003);
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/image/" + imageId, null, null), 200, 120001);
        assertCode(writer.multipart("not image".getBytes(StandardCharsets.UTF_8), writer.csrf("admin")), 200, 50007);
        JSONObject input = new JSONObject().put("title", "HTTP专题").put("description", "HTTP介绍").put("imageId", imageId)
                .put("status", 1).put("sortOrder", 0).put("startsAt", "2020-01-01 00:00:00").put("endsAt", "2099-01-01 00:00:00")
                .put("productIds", new JSONArray(List.of(product)));
        assertCode(reader.raw("POST", "/api/admin/operations/topic/save", input.toString(), reader.csrf("admin")), 403, 10003);
        assertCode(writer.raw("POST", "/api/admin/operations/topic/save", input.toString(), null), 403, 10010);
        String topicId = assertCode(writer.raw("POST", "/api/admin/operations/topic/save", input.toString(), writer.csrf("admin")), 200, 0).getString("data");
        assertCode(reader.raw("GET", "/api/admin/operations/topic/detail/" + topicId, null, null), 200, 0);
        assertCode(writer.raw("GET", "/api/admin/operations/topic/detail/" + topicId, null, null), 403, 10003);
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/detail/" + topicId, null, null), 200, 0);
        assertThat(anonymous.raw("GET", "/api/h5/operations/topic/image/" + topicId, null, null).statusCode()).isEqualTo(200);
        jdbcTemplate.update("UPDATE shiwu_operations_topic SET status=0 WHERE id=?", topicId);
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/detail/" + topicId, null, null), 200, 120001);
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/image/" + topicId, null, null), 200, 120001);
        String deletion = new JSONObject().put("id", topicId).put("version", 0).toString();
        assertCode(reader.raw("POST", "/api/admin/operations/topic/delete", deletion, reader.csrf("admin")), 403, 10003);
        assertCode(writer.raw("POST", "/api/admin/operations/topic/delete", deletion, null), 403, 10010);
        assertCode(writer.raw("POST", "/api/admin/operations/topic/delete", deletion, writer.csrf("admin")), 200, 0);
        assertCode(writer.raw("GET", "/api/admin/operations/topic/save", null, null), 403, 10003);
        assertCode(writer.raw("GET", "/api/admin/operations/topic/not-registered", null, null), 403, 10003);
        assertCode(anonymous.raw("GET", "/api/h5/operations/topic/not-registered", null, null), 401, 10002);
    }

    private byte[] png() throws Exception {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", content);
        return content.toByteArray();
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

        private HttpResponse<String> multipart(byte[] content, String token) throws Exception {
            String boundary = "topicBoundary";
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cover.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(content);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/admin/operations/topic/image/upload"))
                    .timeout(Duration.ofSeconds(20)).header("Content-Type", "multipart/form-data; boundary=" + boundary);
            if (token != null) {
                request.header("X-CSRF-TOKEN", token);
            }
            return client.send(request.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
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
