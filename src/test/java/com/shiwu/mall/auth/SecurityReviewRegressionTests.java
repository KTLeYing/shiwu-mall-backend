package com.shiwu.mall.auth;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.shiwu.mall.admin.service.AdminAccountService;
import com.shiwu.mall.admin.service.AdminManagementService;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import contract.fixture.ContractSecurityConfiguration;
import contract.fixture.ExceptionContractController;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 为独立安全审查发现的行为缺口提供直接回归证据
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ExceptionContractController.class,
        ContractSecurityConfiguration.class})
class SecurityReviewRegressionTests {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Autowired
    private AdminAccountService adminAccountService;

    @Autowired
    private AdminManagementService adminManagementService;

    @Autowired
    @Qualifier("adminSessionRepository")
    private RedisIndexedSessionRepository adminSessionRepository;

    private final List<Browser> browsers = new ArrayList<>();

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.shiwu.mall");

    private CaptureAppender appender;

    /**
     * 捕获本轮安全日志
     */
    @BeforeEach
    void captureLogs() {
        appender = new CaptureAppender();
        appender.start();
        logger.addAppender(appender);
    }

    /**
     * 移除日志收集器并清理本测试会话
     */
    @AfterEach
    void cleanup() {
        logger.detachAppender(appender);
        appender.stop();
        for (Browser browser : browsers) {
            for (var cookie : browser.cookies.getCookieStore().getCookies()) {
                if (!cookie.getValue().isBlank()) {
                    adminSessionRepository.deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8));
                }
            }
        }
    }

    /**
     * 内置超管的任何已有权限关系都不能通过服务撤销
     */
    @Test
    void builtInSuperAdminPermissionsCannotBeRevoked() {
        try {
            for (long permissionId = 1; permissionId <= 4; permissionId++) {
                final long target = permissionId;
                assertThatThrownBy(() -> adminPermissionService.revokePermission(3, target))
                        .isInstanceOfSatisfying(BusinessException.class,
                                exception -> assertThat(exception.getErrorCode().getCode()).isEqualTo(30005));
            }
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role_permission WHERE role_id=3", Long.class)).isEqualTo(4L);
        } finally {
            for (long permissionId = 1; permissionId <= 4; permissionId++) {
                Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role_permission WHERE role_id=3 AND permission_id=?",
                        Long.class, permissionId);
                if (count != null && count == 0) {
                    jdbcTemplate.update("INSERT INTO shiwu_admin_role_permission(id,role_id,permission_id) VALUES(?,3,?)", permissionId + 3, permissionId);
                }
            }
        }
    }

    /**
     * 没有启用角色时登录统一失败且不能建立认证会话
     */
    @Test
    void disabledOnlyRolePreventsLoginAndSessionCreation() throws Exception {
        Browser browser = browser();
        String token = browser.csrf();
        Long id = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_user WHERE username='operator'", Long.class);
        try {
            jdbcTemplate.update("UPDATE shiwu_admin_role SET status=0 WHERE id=1");
            JSONObject response = new JSONObject(browser.send("POST", "/api/admin/auth/login", credentials("operator"), token, null).body());
            assertThat(response.getInt("code")).isEqualTo(30000);
            assertThat(adminSessionRepository.findByPrincipalName("ADMIN:" + id)).isEmpty();
            assertThat(browser.send("GET", "/api/admin/auth/me", null, null, null).statusCode()).isEqualTo(401);
        } finally {
            jdbcTemplate.update("UPDATE shiwu_admin_role SET status=1 WHERE id=1");
        }
    }

    /**
     * 既有身份即使版本未变化也必须具有有效角色
     */
    @Test
    void removingAllEffectiveRolesInvalidatesExistingPrincipal() {
        SessionPrincipal principal = adminAccountService.authenticate("operator", "TestOnlyPassword!23");
        try {
            jdbcTemplate.update("UPDATE shiwu_admin_role SET status=0 WHERE id=1");
            assertThat(adminAccountService.isCurrent(principal)).isFalse();
        } finally {
            jdbcTemplate.update("UPDATE shiwu_admin_role SET status=1 WHERE id=1");
        }
    }

    /**
     * 菜单构树保留可见孩子的目录并过滤禁用父链和循环分支
     */
    @Test
    void menuTreeFiltersLeavesAncestorsAndCycles() {
        try {
            menu(8101, null, "目录", null, 1);
            menu(8102, 8101L, "允许叶子", "workbench:read", 1);
            menu(8103, 8101L, "拒绝叶子", "admin:role:read", 1);
            menu(8104, null, "禁用目录", null, 0);
            menu(8105, 8104L, "禁用目录孩子", "workbench:read", 1);
            menu(8106, null, "无可见孩子目录", null, 1);
            menu(8107, 8106L, "不可见孩子", "admin:role:read", 1);
            menu(8108, null, "循环甲", null, 1);
            menu(8109, 8108L, "循环乙", "workbench:read", 1);
            jdbcTemplate.update("UPDATE shiwu_admin_menu SET parent_id=8109 WHERE id=8108");
            var result = adminPermissionService.menus(List.of("workbench:read"));
            assertThat(result.stream().map(item -> item.getId())).containsExactly("1", "8101");
            var directory = result.get(1);
            assertThat(directory.getChildren()).hasSize(1);
            assertThat(directory.getChildren().get(0).getId()).isEqualTo("8102");
        } finally {
            jdbcTemplate.update("UPDATE shiwu_admin_menu SET parent_id=NULL WHERE id BETWEEN 8101 AND 8109");
            jdbcTemplate.update("DELETE FROM shiwu_admin_menu WHERE id BETWEEN 8101 AND 8109");
        }
    }

    /**
     * 未传分页大小时真实接口遵守设计默认二十条
     */
    @Test
    void accountPageDefaultsToTwentyRecords() throws Exception {
        Browser browser = browser();
        browser.login("admin");
        JSONObject body = new JSONObject(browser.send("GET", "/api/admin/account/page", null, null, null).body());
        assertThat(body.getJSONObject("data").getInt("pageSize")).isEqualTo(20);
    }

    /**
     * 过滤链授权失败记录完整且不含敏感凭证的安全审计字段
     */
    @Test
    void forbiddenActionLogsRealmAccountPermissionAndRequestId() throws Exception {
        Browser browser = browser();
        browser.login("operator");
        String id = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_user WHERE username='operator'", String.class);
        assertThat(browser.send("GET", "/api/admin/account/page", null, null, "audit-denied-test").statusCode()).isEqualTo(403);
        assertThat(appender.messages()).anySatisfy(message -> assertThat(message).contains("[权限校验处理]", "realm=ADMIN",
                "accountId=" + id, "permission=admin:user:read", "requestId=audit-denied-test"));
        assertThat(appender.messages()).noneSatisfy(message -> assertThat(message).contains("TestOnlyPassword!23"));
    }

    /**
     * 方法授权进入异常处理器后也必须保留审计日志
     */
    @Test
    void methodAuthorizationFailureAlsoEmitsSecurityAudit() throws Exception {
        Browser browser = browser();
        assertThat(browser.send("GET", "/__contract/method-denied", null, null, "audit-method-test").statusCode()).isEqualTo(403);
        assertThat(appender.messages()).anySatisfy(message -> assertThat(message).contains("[权限校验处理]", "realm=UNKNOWN",
                "accountId=anonymous", "permission=denyAll()", "requestId=audit-method-test"));
    }

    /**
     * 版本失效日志记录账号与明确原因
     */
    @Test
    void invalidSessionLogsAccountAndReason() throws Exception {
        Browser browser = browser();
        browser.login("operator");
        String id = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_user WHERE username='operator'", String.class);
        jdbcTemplate.update("UPDATE shiwu_admin_user SET auth_version=auth_version+1 WHERE id=?", id);
        assertThat(browser.send("GET", "/api/admin/auth/me", null, null, "audit-invalid-test").statusCode()).isEqualTo(401);
        assertThat(appender.messages()).anySatisfy(message -> assertThat(message).contains("[会话处理]登录状态失效",
                "realm=ADMIN", "accountId=" + id, "reason=account_or_authorization_changed", "requestId=audit-invalid-test"));
    }

    /**
     * 未登记 GET 被拒绝时不能创建第三套容器会话
     */
    @Test
    void fallbackUnknownGetDoesNotCreateContainerSession() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/unregistered/quality-review"))
                .header("Accept", "text/html").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(new JSONObject(response.body()).getInt("code")).isEqualTo(10002);
        boolean containerCookieCreated = response.headers().allValues("Set-Cookie").stream()
                .anyMatch(cookie -> cookie.startsWith("JSESSIONID="));
        assertThat(containerCookieCreated).isFalse();
    }

    /**
     * 服务内部按数值识别同一个短账号 ID 防止前导零绕过自禁用
     */
    @Test
    void numericSelfIdentityCannotBypassTheServiceGuard() {
        createShortAccount(81001, "review_short_operator", 1);
        try {
            assertThatThrownBy(() -> adminManagementService.changeStatus("81001", "081001", 0, "canonical-self-test"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            exception -> assertThat(exception.getErrorCode().getCode()).isEqualTo(30004));
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_admin_user WHERE id=81001", Integer.class)).isEqualTo(1);
        } finally {
            removeShortAccount(81001);
        }
    }

    /**
     * 内部调用规范化目标 ID 后必须清理真实主体索引
     */
    @Test
    void numericTargetNormalizationAlsoCleansTheCanonicalSessionIndex() throws Exception {
        createShortAccount(81003, "review_short_target", 1);
        try {
            Browser browser = browser();
            browser.login("review_short_target");
            String operatorId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_user WHERE username='test_super'", String.class);
            adminManagementService.changeStatus(operatorId, "081003", 0, "canonical-index-test");
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_admin_user WHERE id=81003", Integer.class)).isZero();
            boolean oldSessionStillIndexed = !adminSessionRepository.findByPrincipalName("ADMIN:81003").isEmpty();
            assertThat(oldSessionStillIndexed).isFalse();
        } finally {
            removeShortAccount(81003);
        }
    }

    /**
     * API 拒绝前导零、零和超出 Long 范围的 ID 并保持账号启用
     */
    @ParameterizedTest
    @ValueSource(strings = {"081002", "0", "9223372036854775808", "9999999999999999999"})
    void invalidPublicAccountIdsAreRejectedBeforeAnyStatusChange(String userId) throws Exception {
        createShortAccount(81002, "review_short_super", 3);
        try {
            Browser browser = browser();
            browser.login("review_short_super");
            String body = new JSONObject().put("userId", userId).put("status", 0).toString();
            HttpResponse<String> response = browser.send("POST", "/api/admin/account/change-status", body, browser.csrf(), null);
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(new JSONObject(response.body()).getInt("code")).isEqualTo(10000);
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_admin_user WHERE id=81002", Integer.class)).isEqualTo(1);
        } finally {
            removeShortAccount(81002);
        }
    }

    /**
     * 创建合法短 ID 管理员以覆盖非雪花 ID 的边界
     */
    private void createShortAccount(long id, String username, long roleId) {
        String hash = jdbcTemplate.queryForObject("SELECT password_hash FROM shiwu_admin_user WHERE username='operator'", String.class);
        jdbcTemplate.update("INSERT INTO shiwu_admin_user(id,username,password_hash,display_name,status,auth_version) VALUES(?,?,?,?,1,0)",
                id, username, hash, "短标识回归账号");
        jdbcTemplate.update("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(?,?,?)",
                IdGenerator.nextId(), id, roleId);
    }

    /**
     * 按外键顺序清理短账号测试记录
     */
    private void removeShortAccount(long id) {
        jdbcTemplate.update("DELETE FROM shiwu_admin_user_role WHERE user_id=?", id);
        jdbcTemplate.update("DELETE FROM shiwu_admin_user WHERE id=?", id);
    }

    /**
     * 插入受外键约束的菜单测试数据
     */
    private void menu(long id, Long parentId, String name, String permission, int status) {
        jdbcTemplate.update("INSERT INTO shiwu_admin_menu(id,parent_id,name,route_name,route_path,permission_code,sort_order,status) VALUES(?,?,?,?,?,?,?,?)",
                id, parentId, name, "review_" + id, "/review/" + id, permission, id, status);
    }

    /**
     * 追踪本轮浏览器便于会话清理
     */
    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    /**
     * 创建测试专用凭证 JSON
     */
    private String credentials(String username) throws Exception {
        return new JSONObject().put("username", username).put("password", "TestOnlyPassword!23").toString();
    }

    /**
     * 使用同一 Cookie 容器执行真实认证请求
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        /**
         * 获取当前会话掩码令牌
         */
        String csrf() throws Exception {
            return new JSONObject(send("GET", "/api/admin/auth/csrf", null, null, null).body())
                    .getJSONObject("data").getString("token");
        }

        /**
         * 建立指定测试管理员身份
         */
        void login(String username) throws Exception {
            assertThat(new JSONObject(send("POST", "/api/admin/auth/login", credentials(username), csrf(), null).body()).getInt("code")).isZero();
        }

        /**
         * 发起真实请求并可指定审计请求编号
         */
        HttpResponse<String> send(String method, String path, String body, String csrf, String requestId) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (csrf != null) {
                request.header("X-CSRF-TOKEN", csrf);
            }
            if (requestId != null) {
                request.header("X-Request-Id", requestId);
            }
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    /**
     * 仅在内存收集本次断言使用的日志
     */
    private static class CaptureAppender extends AppenderBase<ILoggingEvent> {

        private final List<String> values = new CopyOnWriteArrayList<>();

        /**
         * 保存已经格式化的日志而不改变真实输出
         */
        @Override
        protected void append(ILoggingEvent event) {
            values.add(event.getFormattedMessage());
        }

        /**
         * 返回本次日志集合
         */
        List<String> messages() {
            return values;
        }
    }
}
