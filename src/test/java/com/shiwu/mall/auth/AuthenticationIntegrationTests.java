package com.shiwu.mall.auth;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.shiwu.mall.admin.service.AdminAccountService;
import com.shiwu.mall.admin.service.AdminManagementService;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.LoginRateLimiter;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.service.MemberAccountService;

import jakarta.servlet.ServletContext;
import org.assertj.core.api.Assertions;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在真实容器验证认证边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthenticationIntegrationTests {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Autowired
    private AdminManagementService adminManagementService;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ServletContext servletContext;

    @Autowired
    @Qualifier("adminSessionRepository")
    private RedisIndexedSessionRepository adminSessionRepository;

    @Autowired
    @Qualifier("h5SessionRepository")
    private RedisIndexedSessionRepository h5SessionRepository;

    private final List<Browser> browsers = new ArrayList<>();

    /**
     * 清理本测试创建的 Redis 会话
     */
    @AfterEach
    void removeOwnedSessions() {
        for (Browser browser : browsers) {
            for (String realm : new String[]{"admin", "h5"}) {
                String id = browser.sessionId(realm);
                if (id != null) {
                    repository(realm).deleteById(id);
                }
            }
        }
    }

    /**
     * 可空账号字段缺失时拒绝认证，避免空值触发系统异常
     */
    @Test
    void incompleteNullableAccountsCannotAuthenticate() {
        String hash = jdbcTemplate.queryForObject("SELECT password_hash FROM shiwu_admin_user WHERE username='test_super'", String.class);
        for (String realm : List.of("admin", "member")) {
            RealmAccountService service = realm.equals("admin")
                    ? applicationContext.getBean(AdminAccountService.class)
                    : applicationContext.getBean(MemberAccountService.class);
            for (String field : List.of("status", "auth_version", "password_hash")) {
                long id = IdGenerator.nextId();
                String table = "shiwu_" + realm + "_user";
                String username = "nullable_" + id;
                try {
                    jdbcTemplate.update("INSERT INTO " + table + "(id,username,password_hash,status,auth_version) VALUES(?,?,?,1,0)",
                            id, username, hash);
                    if (realm.equals("admin")) {
                        jdbcTemplate.update("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(?,?,3)",
                                IdGenerator.nextId(), id);
                    }
                    jdbcTemplate.update("UPDATE " + table + " SET " + field + "=NULL WHERE id=?", id);
                    Assertions.assertThatThrownBy(() -> service.authenticate(username, "TestOnlyPassword!23"))
                            .as(realm + "." + field)
                            .isInstanceOf(BadCredentialsException.class);
                    if (!field.equals("password_hash")) {
                        SessionPrincipal principal = new SessionPrincipal();
                        principal.setId(Long.toString(id));
                        principal.setAuthVersion(0);
                        assertThat(service.isCurrent(principal)).as(realm + "." + field).isFalse();
                    }
                } finally {
                    if (realm.equals("admin")) {
                        jdbcTemplate.update("DELETE FROM shiwu_admin_user_role WHERE user_id=?", id);
                    }
                    jdbcTemplate.update("DELETE FROM " + table + " WHERE id=?", id);
                }
            }
        }
    }

    /**
     * 匿名请求必须得到认证 JSON
     */
    @Test
    void anonymousMeIsUnauthorized() throws Exception {
        for (String realm : new String[]{"admin", "h5"}) {
            HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                    URI.create("http://localhost:" + port + "/api/" + realm + "/auth/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(new JSONObject(response.body()).getInt("code")).isEqualTo(10002);
        }
    }

    /**
     * 两端匿名会话使用独立 Cookie 与 Redis 命名空间
     */
    @Test
    void anonymousSessionsHaveIndependentCookiesAndRepositories() throws Exception {
        Browser browser = browser();
        for (String realm : new String[]{"admin", "h5"}) {
            HttpResponse<String> response = browser.send("GET", "/api/" + realm + "/auth/csrf", null, null);
            assertThat(response.statusCode()).isEqualTo(200);
            String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
            assertThat(cookie).contains("SHIWU_" + realm.toUpperCase() + "_SESSION", "Path=/api/" + realm,
                    "HttpOnly", "SameSite=Lax");
            assertThat(repository(realm).findById(browser.sessionId(realm))).isNotNull();
        }
        assertThat(adminSessionRepository.findById(browser.sessionId("h5"))).isNull();
        assertThat(h5SessionRepository.findById(browser.sessionId("admin"))).isNull();
        assertThat(applicationContext.containsBean("springSessionRepositoryFilter")).isFalse();
        assertThat(servletContext.getFilterRegistration("adminSessionFilter").getUrlPatternMappings()).containsExactly("/api/admin/*");
        assertThat(servletContext.getFilterRegistration("h5SessionFilter").getUrlPatternMappings()).containsExactly("/api/h5/*");
    }

    /**
     * 不存在账号的失败计数在真实 Redis 达到阈值后返回限流状态
     */
    @Test
    void failedLoginsAreRateLimitedWithoutDisablingOtherRealm() throws Exception {
        Browser browser = browser();
        String token = browser.csrf("admin");
        String username = "missing_" + UUID.randomUUID().toString().substring(0, 8);
        for (int attempt = 0; attempt < 5; attempt++) {
            assertCode(browser.login("admin", username, token), 200, 30000);
        }
        assertCode(browser.login("admin", username, token), 429, 30002);
        assertCode(browser.login("h5", username, browser.csrf("h5")), 200, 40000);
        for (int attempt = 0; attempt < 30; attempt++) {
            assertThat(loginRateLimiter.allow("H5", username, "test-source-" + username)).isTrue();
        }
        assertThat(loginRateLimiter.allow("H5", username, "test-source-" + username)).isFalse();
    }

    /**
     * 并发禁用不能越过最后一个可用超级管理员保护
     */
    @Test
    void concurrentStatusChangesPreserveTheLastSuperAdmin() throws Exception {
        List<Long> original = jdbcTemplate.queryForList("SELECT DISTINCT u.id FROM shiwu_admin_user u JOIN shiwu_admin_user_role ur "
                + "ON ur.user_id=u.id JOIN shiwu_admin_role r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN' AND u.status=1", Long.class);
        long firstId = IdGenerator.nextId();
        long secondId = IdGenerator.nextId();
        String hash = jdbcTemplate.queryForObject("SELECT password_hash FROM shiwu_admin_user WHERE username='test_super'", String.class);
        for (long id : new long[]{firstId, secondId}) {
            jdbcTemplate.update("INSERT INTO shiwu_admin_user(id,username,password_hash,display_name,status,auth_version) VALUES(?,?,?,?,1,0)",
                    id, "parallel_" + id, hash, "并发保护测试");
            jdbcTemplate.update("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(?,?,3)",
                    IdGenerator.nextId(), id);
        }
        try {
            for (Long id : original) {
                jdbcTemplate.update("UPDATE shiwu_admin_user SET status=0 WHERE id=?", id);
            }
            var one = CompletableFuture.supplyAsync(() -> changeStatusResult(secondId, firstId));
            var two = CompletableFuture.supplyAsync(() -> changeStatusResult(firstId, secondId));
            assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(0, 30003);
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_user WHERE id IN (?,?) AND status=1", Long.class,
                    firstId, secondId)).isEqualTo(1L);
        } finally {
            for (Long id : original) {
                jdbcTemplate.update("UPDATE shiwu_admin_user SET status=1 WHERE id=?", id);
            }
            jdbcTemplate.update("DELETE FROM shiwu_admin_user_role WHERE user_id IN (?,?)", firstId, secondId);
            jdbcTemplate.update("DELETE FROM shiwu_admin_user WHERE id IN (?,?)", firstId, secondId);
        }
    }

    /**
     * 捕获业务保护结果供并发断言
     */
    private int changeStatusResult(long operatorId, long targetId) {
        try {
            adminManagementService.changeStatus(Long.toString(operatorId), Long.toString(targetId), 0, "parallel-test");
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    /**
     * 登录轮换会话并持久化索引且不能跨端重放
     */
    @Test
    void loginRotatesSessionAndCrossRealmReplayFails() throws Exception {
        Browser browser = browser();
        String token = browser.csrf("admin");
        String oldId = browser.sessionId("admin");
        assertCode(browser.login("admin", "operator", token), 200, 0);
        String id = browser.sessionId("admin");
        assertThat(id).isNotEqualTo(oldId);
        assertThat(adminSessionRepository.findById(oldId)).isNull();
        JSONObject me = assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 200, 0).getJSONObject("data");
        assertThat(me.getJSONArray("roleCodes").length()).isEqualTo(1);
        assertThat(me.getJSONArray("roleCodes").getString(0)).isEqualTo("OPERATOR");
        assertThat(adminSessionRepository.findByPrincipalName("ADMIN:" + me.getString("id"))).containsKey(id);
        String cookieValue = browser.cookie("admin");
        HttpResponse<String> replay = HttpClient.newHttpClient().send(HttpRequest.newBuilder(uri("/api/h5/auth/me"))
                .header("Cookie", "SHIWU_H5_SESSION=" + cookieValue).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertCode(replay, 401, 10002);
        assertThat(h5SessionRepository.findById(id)).isNull();
    }

    /**
     * 同一浏览器同时持有两端身份且独立退出
     */
    @Test
    void bothRealmsStayLoggedInAndLogoutIndependently() throws Exception {
        Browser browser = browser();
        assertCode(browser.login("admin", "operator", browser.csrf("admin")), 200, 0);
        String username = "member_" + UUID.randomUUID().toString().substring(0, 8);
        String token = browser.csrf("h5");
        assertCode(browser.send("POST", "/api/h5/auth/register", credentials(username), token), 200, 0);
        assertCode(browser.login("h5", username, token), 200, 0);
        assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 200, 0);
        assertCode(browser.send("GET", "/api/h5/auth/me", null, null), 200, 0);
        String oldToken = browser.csrf("h5");
        assertCode(browser.send("POST", "/api/h5/auth/logout", "{}", oldToken), 200, 0);
        assertCode(browser.send("GET", "/api/h5/auth/me", null, null), 401, 10002);
        assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 200, 0);
        assertCode(browser.send("POST", "/api/h5/auth/logout", "{}", oldToken), 403, 10010);
    }

    /**
     * 登录注册退出全部要求当前端有效令牌且登录后旧令牌失效
     */
    @Test
    void csrfRejectsMissingWrongCrossRealmAndPreLoginTokens() throws Exception {
        Browser browser = browser();
        assertCode(browser.send("POST", "/api/admin/auth/login", credentials("operator"), null), 403, 10010);
        String adminToken = browser.csrf("admin");
        assertThat(browser.csrf("admin")).isNotEqualTo(adminToken);
        String h5Token = browser.csrf("h5");
        assertCode(browser.send("POST", "/api/admin/auth/login", credentials("operator"), h5Token), 403, 10010);
        assertCode(browser.send("POST", "/api/h5/auth/register", credentials("csrf_test"), "wrong"), 403, 10010);
        assertCode(browser.login("admin", "operator", adminToken), 200, 0);
        assertCode(browser.send("POST", "/api/admin/auth/logout", "{}", adminToken), 403, 10010);
        assertCode(browser.send("POST", "/api/admin/auth/logout", "{}", browser.csrf("admin")), 200, 0);
    }

    /**
     * 三个角色得到各自真实动作权限与菜单
     */
    @Test
    void rolePermissionsProtectEveryManagementAction() throws Exception {
        Browser operator = browser();
        assertCode(operator.login("admin", "operator", operator.csrf("admin")), 200, 0);
        assertCode(operator.send("GET", "/api/admin/workbench/summary", null, null), 200, 0);
        assertCode(operator.send("GET", "/api/admin/account/page", null, null), 403, 10003);
        assertThat(assertCode(operator.send("GET", "/api/admin/auth/menus", null, null), 200, 0)
                .getJSONArray("data").length()).isEqualTo(1);
        Browser admin = browser();
        assertCode(admin.login("admin", "admin", admin.csrf("admin")), 200, 0);
        JSONObject page = assertCode(admin.send("GET", "/api/admin/account/page", null, null), 200, 0).getJSONObject("data");
        assertThat(page.getJSONArray("records").getJSONObject(0).get("id")).isInstanceOf(String.class);
        assertCode(admin.send("POST", "/api/admin/account/change-status", "{\"userId\":\"1\",\"status\":0}",
                admin.csrf("admin")), 403, 10003);
        assertCode(admin.send("GET", "/api/admin/role/list", null, null), 403, 10003);
        Browser superAdmin = browser();
        assertCode(superAdmin.login("admin", "test_super", superAdmin.csrf("admin")), 200, 0);
        assertCode(superAdmin.send("GET", "/api/admin/role/list", null, null), 200, 0);
        String id = assertCode(superAdmin.send("GET", "/api/admin/auth/me", null, null), 200, 0)
                .getJSONObject("data").getString("id");
        assertCode(superAdmin.send("POST", "/api/admin/account/change-status", "{\"userId\":\"" + id + "\",\"status\":0}",
                superAdmin.csrf("admin")), 200, 30004);
    }

    /**
     * 账号禁用事务更新版本并清理索引会话
     */
    @Test
    void disablingAccountInvalidatesItsExistingSession() throws Exception {
        Browser target = browser();
        assertCode(target.login("admin", "operator", target.csrf("admin")), 200, 0);
        String id = assertCode(target.send("GET", "/api/admin/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        Browser supervisor = browser();
        assertCode(supervisor.login("admin", "test_super", supervisor.csrf("admin")), 200, 0);
        String token = supervisor.csrf("admin");
        try {
            assertCode(supervisor.send("POST", "/api/admin/account/change-status", "{\"userId\":\"" + id + "\",\"status\":0}", token), 200, 0);
            assertCode(target.send("GET", "/api/admin/auth/me", null, null), 401, 10002);
            assertThat(adminSessionRepository.findByPrincipalName("ADMIN:" + id)).isEmpty();
        } finally {
            jdbcTemplate.update("UPDATE shiwu_admin_user SET status=1,auth_version=auth_version+1 WHERE id=?", id);
        }
    }

    /**
     * 即使旧会话未主动清理版本变更仍在下一次请求拒绝
     */
    @Test
    void versionChangeRejectsPersistedOldPermissions() throws Exception {
        Browser browser = browser();
        assertCode(browser.login("admin", "admin", browser.csrf("admin")), 200, 0);
        String id = assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        jdbcTemplate.update("UPDATE shiwu_admin_user SET auth_version=auth_version+1 WHERE id=?", id);
        assertCode(browser.send("GET", "/api/admin/account/page", null, null), 401, 10002);
        assertThat(adminSessionRepository.findByPrincipalName("ADMIN:" + id)).isEmpty();
    }

    /**
     * 撤销权限在同一事务递增版本并清理索引
     */
    @Test
    void permissionRevocationInvalidatesAllOldRoleSessions() throws Exception {
        Browser browser = browser();
        assertCode(browser.login("admin", "operator", browser.csrf("admin")), 200, 0);
        String id = assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 200, 0).getJSONObject("data").getString("id");
        try {
            adminPermissionService.revokePermission(1, 1);
            assertThat(adminSessionRepository.findByPrincipalName("ADMIN:" + id)).isEmpty();
            assertCode(browser.send("GET", "/api/admin/workbench/summary", null, null), 401, 10002);
        } finally {
            jdbcTemplate.update("INSERT INTO shiwu_admin_role_permission(id,role_id,permission_id) VALUES(1,1,1)");
        }
    }

    /**
     * 空闲与绝对期限均能独立使身份失效
     */
    @Test
    void idleAndAbsoluteExpiryAreBothEnforced() throws Exception {
        Browser browser = browser();
        assertCode(browser.login("admin", "operator", browser.csrf("admin")), 200, 0);
        var session = adminSessionRepository.findById(browser.sessionId("admin"));
        session.setMaxInactiveInterval(Duration.ofSeconds(1));
        session.setLastAccessedTime(Instant.now().minusSeconds(5));
        adminSessionRepository.save(session);
        assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 401, 10002);
        assertCode(browser.login("admin", "operator", browser.csrf("admin")), 200, 0);
        session = adminSessionRepository.findById(browser.sessionId("admin"));
        SecurityContext applicationContext = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        ((SessionPrincipal) applicationContext.getAuthentication().getPrincipal()).setLoginAt(Instant.now().minus(Duration.ofDays(4)));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, applicationContext);
        adminSessionRepository.save(session);
        assertCode(browser.send("GET", "/api/admin/auth/me", null, null), 401, 10002);
    }

    /**
     * 注册规范化与并发重复约束产生稳定错误码
     */
    @Test
    void registrationNormalizesAndDatabaseRejectsDuplicates() throws Exception {
        String username = "u_" + UUID.randomUUID().toString().substring(0, 8);
        Browser first = browser();
        Browser second = browser();
        String firstToken = first.csrf("h5");
        String secondToken = second.csrf("h5");
        var one = CompletableFuture.supplyAsync(() -> uncheckedRegister(first, username.toUpperCase(), firstToken));
        var two = CompletableFuture.supplyAsync(() -> uncheckedRegister(second, " " + username + " ", secondToken));
        assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(0, 40001);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_member_user WHERE username=?", Long.class, username)).isEqualTo(1L);
        assertCode(first.send("POST", "/api/h5/auth/register", "{\"username\":\"valid_name\",\"password\":\"short\"}", firstToken), 400, 10000);
    }

    /**
     * 转换并发任务中的已检查异常
     */
    private int uncheckedRegister(Browser browser, String username, String token) {
        try {
            return new JSONObject(browser.send("POST", "/api/h5/auth/register", credentials(username), token).body()).getInt("code");
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * 创建并追踪当前测试浏览器
     */
    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    /**
     * 按端返回仓库
     */
    private RedisIndexedSessionRepository repository(String realm) {
        return "admin".equals(realm) ? adminSessionRepository : h5SessionRepository;
    }

    /**
     * 构建当前真实容器地址
     */
    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /**
     * 创建仅测试使用的凭证 JSON
     */
    private String credentials(String username) throws JSONException {
        return new JSONObject().put("username", username).put("password", "TestOnlyPassword!23").put("email", "fixture@example.test").put("phone", "13800138000").put("gender", "UNDISCLOSED").put("birthday", "2000-01-01").toString();
    }

    /**
     * 验证安全响应状态和公共请求编号
     */
    private JSONObject assertCode(HttpResponse<String> response, int status, int code) throws JSONException {
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).withFailMessage(response.body()).isEqualTo(code);
        assertThat(body.getString("requestId")).isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
        return body;
    }

    /**
     * 使用真实 Cookie 管理器模拟一个浏览器上下文
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        /**
         * 获取指定端的当前令牌
         */
        String csrf(String realm) throws Exception {
            return assertCode(send("GET", "/api/" + realm + "/auth/csrf", null, null), 200, 0)
                    .getJSONObject("data").getString("token");
        }

        /**
         * 登录指定身份域
         */
        HttpResponse<String> login(String realm, String username, String token) throws Exception {
            return send("POST", "/api/" + realm + "/auth/login", credentials(username), token);
        }

        /**
         * 获取浏览器保存的会话 Cookie 值
         */
        String cookie(String realm) {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals("SHIWU_" + realm.toUpperCase() + "_SESSION"))
                    .map(HttpCookie::getValue).findFirst().orElse(null);
        }

        /**
         * 还原默认 Cookie 编码以检查真实 Redis 仓库
         */
        String sessionId(String realm) {
            String value = cookie(realm);
            return value == null || value.isBlank() ? null : new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
        }

        /**
         * 发送真实 HTTP 请求且不读取浏览器以外的会话
         */
        HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15));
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
