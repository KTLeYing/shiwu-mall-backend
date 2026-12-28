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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.shiwu.mall.common.util.IdGenerator;

import org.json.JSONObject;
import org.json.JSONException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

/**
 * 真实 HTTP、Redis、数据库验证账号安全；短码仅从测试邮件获取
 */
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MemberSecurityHttpTests {

    private static final String SCOPE = "security-http-test-" + UUID.randomUUID();
    private static final String PREFIX = "/api/h5/member/security";

    @LocalServerPort
    private int port;

    /**
     * 仅用于独立夹具校验及模拟历史版本变化
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    @Qualifier("h5SessionRepository")
    private RedisIndexedSessionRepository h5SessionRepository;

    @Autowired
    @Qualifier("memberSecurityMailExecutor")
    private ThreadPoolTaskExecutor memberSecurityMailExecutor;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private final List<Browser> browsers = new ArrayList<>();

    /**
     * 独占验证码命名空间，避免影响其他测试与本地会话
     */
    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("app.member.security.environment", () -> SCOPE);
    }

    /**
     * 从模拟收件箱提取短码，并验证真实发送点不处于数据库事务
     */
    @BeforeEach
    void captureMail() {
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            SimpleMailMessage message = invocation.getArgument(0);
            Matcher matcher = Pattern.compile("[0-9]{8}").matcher(message.getText());
            assertThat(matcher.find()).isTrue();
            codes.put(message.getTo()[0], matcher.group());
            return null;
        }).when(javaMailSender).send(any(SimpleMailMessage.class));
    }

    /**
     * 只清理独占短码键和本类创建的会话，不清空共享 Redis
     */
    @AfterEach
    void cleanOwnedRedis() {
        await().atMost(Duration.ofSeconds(5)).until(() -> memberSecurityMailExecutor.getActiveCount() == 0
                && memberSecurityMailExecutor.getThreadPoolExecutor().getQueue().isEmpty());
        var ownedKeys = stringRedisTemplate.keys("shiwu-mall:member:security:" + SCOPE + ":*");
        if (ownedKeys != null && !ownedKeys.isEmpty()) {
            stringRedisTemplate.delete(ownedKeys);
        }
        for (Browser browser : browsers) {
            browser.cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> "SHIWU_H5_SESSION".equals(cookie.getName()) && !cookie.getValue().isBlank())
                    .forEach(cookie -> h5SessionRepository.deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
        }
    }

    /**
     * 所有新增路由校验登录、CSRF、方法与默认拒绝边界
     */
    @Test
    void routesRequireAuthenticationCsrfAndExactRegistration() throws Exception {
        Browser anonymous = browser();
        check(anonymous.raw("GET", PREFIX + "/summary", null, null), 401, 10002);
        for (String path : List.of("/email/send", "/email/verify", "/password/change")) {
            check(anonymous.raw("POST", PREFIX + path, "{}", null), 403, 10010);
            check(anonymous.raw("POST", PREFIX + path, "{}", anonymous.csrf()), 401, 10002);
        }
        check(anonymous.raw("POST", PREFIX + "/password/reset/send", "{}", null), 403, 10010);
        check(anonymous.raw("POST", PREFIX + "/password/reset", "{}", null), 403, 10010);
        check(anonymous.raw("POST", PREFIX + "/password/reset/send", "{}", anonymous.csrf()), 400, 10000);
        Browser owner = member(uniqueEmail());
        check(owner.raw("GET", PREFIX + "/email/send", null, null), 403, 10003);
        check(owner.raw("GET", PREFIX + "/not-registered", null, null), 403, 10003);
    }

    /**
     * 验证、找回、改密主流程及全部旧会话失效，接口和日志均不暴露短码
     */
    @Test
    void verifiedEmailResetsPasswordAndChangeRevokesAllSessions(CapturedOutput output) throws Exception {
        Browser owner = member(uniqueEmail());
        Browser secondSession = login(owner.username, owner.password);
        JSONObject summary = check(owner.get("/summary"), 200, 0).getJSONObject("data");
        assertThat(summary.getBoolean("emailVerified")).isFalse();
        assertThat(summary.getString("maskedEmail")).doesNotContain(owner.email);
        String code = sendVerify(owner);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 0);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 40012);
        assertThat(check(owner.get("/summary"), 200, 0).getJSONObject("data").getBoolean("emailVerified")).isTrue();
        Browser anonymous = browser();
        codes.remove(owner.email);
        check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
        String resetCode = awaitCode(owner.email);
        String resetPassword = UUID.randomUUID().toString();
        JSONObject reset = json("username", owner.username, "email", owner.email, "code", resetCode, "newPassword", resetPassword);
        check(anonymous.post("/password/reset", reset), 200, 0);
        check(anonymous.post("/password/reset", reset), 200, 40012);
        check(owner.get("/summary"), 401, 10002);
        check(secondSession.get("/summary"), 401, 10002);
        check(browser().loginResponse(owner.username, owner.password), 200, 40000);
        Browser changed = login(owner.username, resetPassword);
        check(changed.post("/password/change", json("currentPassword", "wrong-password", "newPassword", UUID.randomUUID().toString())), 200, 40011);
        check(changed.post("/password/change", json("currentPassword", resetPassword, "newPassword", "短".repeat(25))), 200, 40004);
        String nextPassword = UUID.randomUUID().toString();
        check(changed.post("/password/change", json("currentPassword", resetPassword, "newPassword", nextPassword)), 200, 0);
        check(changed.get("/summary"), 401, 10002);
        login(owner.username, nextPassword);
        assertThat(output.getAll()).doesNotContain(code, resetCode, owner.email);
    }

    /**
     * 同邮箱普通联系资料可重复，但验证绑定由数据库唯一约束保护
     */
    @Test
    void sharedContactEmailDoesNotAllowTwoVerifiedOwners() throws Exception {
        String email = uniqueEmail();
        Browser first = member(email);
        Browser second = member(email);
        String firstCode = sendVerify(first);
        String secondCode = sendVerify(second);
        check(first.post("/email/verify", json("code", firstCode, "contactVersion", 0)), 200, 0);
        check(second.post("/email/verify", json("code", secondCode, "contactVersion", 0)), 200, 40014);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_member_verified_email WHERE verified_email=?", Integer.class, email)).isEqualTo(1);
    }

    /**
     * 联系资料版本变化拒绝旧码；仅邮箱变化撤销验证绑定
     */
    @Test
    void contactChangesInvalidateChallengesAndRevokeOnlyChangedEmail() throws Exception {
        Browser owner = member(uniqueEmail());
        String code = sendVerify(owner);
        saveContact(owner, owner.email, 0);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 40010);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 1)), 200, 40012);
        clearSendCooldown();
        check(owner.post("/email/send", json("currentPassword", owner.password, "contactVersion", 1)), 200, 0);
        check(owner.post("/email/verify", json("code", codes.get(owner.email), "contactVersion", 1)), 200, 0);
        saveContact(owner, owner.email, 1);
        assertThat(check(owner.get("/summary"), 200, 0).getJSONObject("data").getBoolean("emailVerified")).isTrue();
        saveContact(owner, uniqueEmail(), 2);
        assertThat(check(owner.get("/summary"), 200, 0).getJSONObject("data").getBoolean("emailVerified")).isFalse();
        Browser anonymous = browser();
        check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
        check(anonymous.post("/password/reset", json("username", owner.username, "email", owner.email,
                "code", code, "newPassword", UUID.randomUUID().toString())), 200, 40012);
    }

    /**
     * 错误尝试、限流、未知账号和发送故障保持安全边界
     */
    @Test
    void attemptsRateLimitsUnknownAccountsAndMailFailure() throws Exception {
        Browser owner = member(uniqueEmail());
        String code = sendVerify(owner);
        check(owner.post("/email/send", json("currentPassword", owner.password, "contactVersion", 0)), 200, 40013);
        for (int i = 0; i < 5; i++) {
            check(owner.post("/email/verify", json("code", "invalid!", "contactVersion", 0)), 200, 40012);
        }
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 40012);
        Browser anonymous = browser();
        check(anonymous.post("/password/reset/send", json("username", "missing_" + IdGenerator.nextId(), "email", uniqueEmail())), 200, 0);
        check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
        clearSendCooldown();
        doThrow(new MailSendException("private SMTP fixture")).when(javaMailSender).send(any(SimpleMailMessage.class));
        check(owner.post("/email/send", json("currentPassword", owner.password, "contactVersion", 0)), 200, 40014);
        assertThat(stringRedisTemplate.keys("shiwu-mall:member:security:" + SCOPE + ":verify:*")).isEmpty();
        for (int attempt = 0; attempt < 5; attempt++) {
            check(owner.post("/password/change", json("currentPassword", "wrong-password", "newPassword", UUID.randomUUID().toString())), 200, 40011);
        }
        check(owner.post("/password/change", json("currentPassword", owner.password, "newPassword", UUID.randomUUID().toString())), 200, 40013);
    }

    /**
     * 并发验证及密码找回都只成功一次，认证版本变化拒绝旧挑战
     */
    @Test
    void concurrentConfirmationConsumesOnlyOnceAndRejectsOldAuthVersion() throws Exception {
        Browser owner = member(uniqueEmail());
        String code = sendVerify(owner);
        String token = owner.csrf();
        JSONObject input = json("code", code, "contactVersion", 0);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> owner.asyncCode("/email/verify", input, token));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> owner.asyncCode("/email/verify", input, token));
        assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(0, 40012);
        Browser anonymous = browser();
        codes.remove(owner.email);
        check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
        String resetCode = awaitCode(owner.email);
        String resetToken = anonymous.csrf();
        JSONObject reset = json("username", owner.username, "email", owner.email, "code", resetCode, "newPassword", UUID.randomUUID().toString());
        CompletableFuture<Integer> resetFirst = CompletableFuture.supplyAsync(() -> anonymous.asyncCode("/password/reset", reset, resetToken));
        CompletableFuture<Integer> resetSecond = CompletableFuture.supplyAsync(() -> anonymous.asyncCode("/password/reset", reset, resetToken));
        assertThat(List.of(resetFirst.get(), resetSecond.get())).containsExactlyInAnyOrder(0, 40012);
        Browser current = login(owner.username, reset.getString("newPassword"));
        clearSendCooldown();
        String oldCode = sendVerify(current);
        check(current.post("/password/change", json("currentPassword", reset.getString("newPassword"), "newPassword", owner.password)), 200, 0);
        Browser newer = login(owner.username, owner.password);
        check(newer.post("/email/verify", json("code", oldCode, "contactVersion", 0)), 200, 40012);
    }

    private void clearSendCooldown() {
        var keys = stringRedisTemplate.keys("shiwu-mall:member:security:" + SCOPE + ":send-cooldown:*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    /**
     * 匿名匹配与不匹配请求均在 SMTP 阻塞期间完成，不暴露配对的发送耗时
     */
    @Test
    void anonymousResetSendNeverWaitsForSmtp() throws Exception {
        Browser owner = member(uniqueEmail());
        String code = sendVerify(owner);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 0);
        CountDownLatch smtpEntered = new CountDownLatch(1);
        CountDownLatch releaseSmtp = new CountDownLatch(1);
        CountDownLatch smtpFinished = new CountDownLatch(1);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            smtpEntered.countDown();
            try {
                assertThat(releaseSmtp.await(10, TimeUnit.SECONDS)).isTrue();
            } finally {
                smtpFinished.countDown();
            }
            return null;
        }).when(javaMailSender).send(any(SimpleMailMessage.class));
        Browser anonymous = browser();
        String csrf = anonymous.csrf();
        JSONObject matchingInput = json("username", owner.username, "email", owner.email);
        CompletableFuture<HttpResponse<String>> matching = asyncResetSend(anonymous, matchingInput, csrf);
        try {
            assertThat(smtpEntered.await(5, TimeUnit.SECONDS)).isTrue();
            JSONObject matched = check(matching.get(2, TimeUnit.SECONDS), 200, 0);
            JSONObject unknown = check(asyncResetSend(anonymous,
                    json("username", "missing_" + IdGenerator.nextId(), "email", uniqueEmail()), csrf).get(2, TimeUnit.SECONDS), 200, 0);
            JSONObject mismatched = check(asyncResetSend(anonymous,
                    json("username", owner.username, "email", uniqueEmail()), csrf).get(2, TimeUnit.SECONDS), 200, 0);
            assertThat(matched.isNull("data")).isEqualTo(unknown.isNull("data")).isEqualTo(mismatched.isNull("data"));
            assertThat(smtpFinished.getCount()).isEqualTo(1);
        } finally {
            releaseSmtp.countDown();
            assertThat(smtpFinished.await(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    /**
     * 异步 SMTP 失败与有界队列拒绝均统一响应，并只清除当前找回挑战
     */
    @Test
    void anonymousMailFailureAndQueueRejectionKeepUniformResponse(CapturedOutput output) throws Exception {
        Browser owner = member(uniqueEmail());
        String code = sendVerify(owner);
        check(owner.post("/email/verify", json("code", code, "contactVersion", 0)), 200, 0);
        doThrow(new MailSendException("blocked-secret-smtp-detail")).when(javaMailSender).send(any(SimpleMailMessage.class));
        Browser anonymous = browser();
        check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(
                stringRedisTemplate.keys("shiwu-mall:member:security:" + SCOPE + ":reset:*")).isEmpty());
        await().atMost(Duration.ofSeconds(5)).until(() -> memberSecurityMailExecutor.getActiveCount() == 0);
        clearSendCooldown();
        CountDownLatch started = new CountDownLatch(memberSecurityMailExecutor.getCorePoolSize());
        CountDownLatch release = new CountDownLatch(1);
        Runnable blocker = () -> {
            started.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            for (int thread = 0; thread < memberSecurityMailExecutor.getCorePoolSize(); thread++) {
                memberSecurityMailExecutor.execute(blocker);
            }
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            int queueSlots = memberSecurityMailExecutor.getThreadPoolExecutor().getQueue().remainingCapacity();
            assertThat(queueSlots).isBetween(1, 64);
            for (int slot = 0; slot < queueSlots; slot++) {
                memberSecurityMailExecutor.execute(blocker);
            }
            check(anonymous.post("/password/reset/send", json("username", owner.username, "email", owner.email)), 200, 0);
            assertThat(stringRedisTemplate.keys("shiwu-mall:member:security:" + SCOPE + ":reset:*")).isEmpty();
            assertThat(check(owner.get("/summary"), 200, 0).getJSONObject("data").getBoolean("emailVerified")).isTrue();
        } finally {
            release.countDown();
        }
        assertThat(output.getAll()).doesNotContain("blocked-secret-smtp-detail", owner.email);
    }

    private CompletableFuture<HttpResponse<String>> asyncResetSend(Browser browser, JSONObject input, String csrf) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return browser.raw("POST", PREFIX + "/password/reset/send", input.toString(), csrf);
            } catch (Exception exception) {
                throw new IllegalStateException("测试HTTP请求失败", exception);
            }
        });
    }

    private String awaitCode(String email) {
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(codes.get(email)).matches("[0-9]{8}"));
        return codes.get(email);
    }

    private void saveContact(Browser owner, String email, int version) throws Exception {
        JSONObject input = json("email", email, "phone", "13800138000", "gender", "UNDISCLOSED", "birthday", "2000-01-01",
                "contactVersion", version, "emailNotificationEnabled", false);
        check(owner.raw("POST", "/api/h5/member/contact/save", input.toString(), owner.csrf()), 200, 0);
    }

    private String sendVerify(Browser owner) throws Exception {
        JSONObject result = check(owner.post("/email/send", json("currentPassword", owner.password, "contactVersion", 0)), 200, 0);
        assertThat(result.has("data") && !result.isNull("data")).isFalse();
        assertThat(codes.get(owner.email)).matches("[0-9]{8}");
        return codes.get(owner.email);
    }

    private String uniqueEmail() {
        return "security-" + UUID.randomUUID() + "@example.test";
    }

    private Browser member(String email) throws Exception {
        Browser owner = browser();
        owner.username = "sec_" + IdGenerator.nextId();
        owner.password = UUID.randomUUID().toString();
        owner.email = email;
        JSONObject input = json("username", owner.username, "password", owner.password, "email", email, "phone", "13800138000",
                "gender", "UNDISCLOSED", "birthday", "2000-01-01", "emailNotificationEnabled", false);
        check(owner.raw("POST", "/api/h5/auth/register", input.toString(), owner.csrf()), 200, 0);
        check(owner.loginResponse(owner.username, owner.password), 200, 0);
        return owner;
    }

    private Browser login(String username, String password) throws Exception {
        Browser browser = browser();
        browser.username = username;
        browser.password = password;
        check(browser.loginResponse(username, password), 200, 0);
        browser.email = jdbcTemplate.queryForObject("SELECT email FROM shiwu_member_user WHERE username=?", String.class, username);
        return browser;
    }

    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    private JSONObject json(Object... values) throws JSONException {
        JSONObject json = new JSONObject();
        for (int index = 0; index < values.length; index += 2) {
            json.put(values[index].toString(), values[index + 1]);
        }
        return json;
    }

    private JSONObject check(HttpResponse<String> response, int status, int code) throws JSONException {
        assertThat(response.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).isEqualTo(code);
        return body;
    }

    /**
     * 独立 Cookie 容器，通过真实端口和 CSRF 访问接口
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
        private String username;
        private String password;
        private String email;

        private String csrf() throws Exception {
            return check(raw("GET", "/api/h5/auth/csrf", null, null), 200, 0).getJSONObject("data").getString("token");
        }

        private HttpResponse<String> loginResponse(String username, String password) throws Exception {
            return raw("POST", "/api/h5/auth/login", json("username", username, "password", password).toString(), csrf());
        }

        private HttpResponse<String> get(String path) throws Exception {
            return raw("GET", PREFIX + path, null, null);
        }

        private HttpResponse<String> post(String path, JSONObject input) throws Exception {
            return raw("POST", PREFIX + path, input.toString(), csrf());
        }

        private int asyncCode(String path, JSONObject input, String csrf) {
            try {
                return new JSONObject(raw("POST", PREFIX + path, input.toString(), csrf).body()).getInt("code");
            } catch (Exception exception) {
                throw new IllegalStateException("测试HTTP请求失败", exception);
            }
        }

        private HttpResponse<String> raw(String method, String path, String body, String csrf) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(30));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (csrf != null) {
                request.header("X-CSRF-TOKEN", csrf);
            }
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
    }
}
