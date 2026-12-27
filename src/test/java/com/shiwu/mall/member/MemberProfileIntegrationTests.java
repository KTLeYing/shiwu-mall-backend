package com.shiwu.mall.member;

import java.time.LocalDate;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberProfileSaveRequest;
import com.shiwu.mall.member.dto.request.RegisterRequest;
import com.shiwu.mall.member.dto.vo.MemberMeVO;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.service.MemberAccountService;
import com.shiwu.mall.member.service.MemberProfileService;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 通过正式 Mapper 事务及真实 HTTP 验证会员资料、图片和会话边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.order.close-job-enabled=false")
class MemberProfileIntegrationTests {

    @LocalServerPort
    private int port;

    @Autowired
    private MemberProfileService memberProfileService;

    @Autowired
    private MemberAccountService memberAccountService;

    /**
     * 测试仅通过 JDBC 创建夹具并校验最终持久化状态
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    @Qualifier("h5SessionRepository")
    private RedisIndexedSessionRepository h5SessionRepository;

    private final List<Browser> browsers = new ArrayList<>();

    /**
     * 仅清理本测试持有的独立会话
     */
    @AfterEach
    void cleanSessions() {
        for (Browser browser : browsers) {
            browser.cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> "SHIWU_H5_SESSION".equals(cookie.getName()) && !cookie.getValue().isBlank())
                    .forEach(cookie -> h5SessionRepository.deleteById(new String(
                            Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
        }
    }

    /**
     * 历史会员并发读取补号一次，固定编号且不改认证版本和资料版本
     */
    @Test
    void legacyNumberIsAssignedOnceUnderConcurrentReads() throws Exception {
        String memberId = member();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<MemberMeVO> first = CompletableFuture.supplyAsync(() -> currentAfter(start, memberId));
        CompletableFuture<MemberMeVO> second = CompletableFuture.supplyAsync(() -> currentAfter(start, memberId));
        start.countDown();
        MemberMeVO one = first.get(10, TimeUnit.SECONDS);
        MemberMeVO two = second.get(10, TimeUnit.SECONDS);
        assertThat(one.getMemberNo()).matches("SW[0-9A-F]{16}").isEqualTo(two.getMemberNo());
        assertThat(one.getAvatarUrl()).isEmpty();
        assertThat(one.getProfileVersion()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT auth_version FROM shiwu_member_user WHERE id=?", Long.class, memberId)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT update_by FROM shiwu_member_user WHERE id=?", String.class, memberId)).isEqualTo(memberId);
    }

    /**
     * 注册生成唯一固定编号，用户名碰撞仍为原业务错误
     */
    @Test
    void registrationGeneratesUniqueFixedNumbersAndKeepsUsernameConflict() {
        RegisterRequest first = registration();
        RegisterRequest second = registration();
        memberAccountService.register(first);
        memberAccountService.register(second);
        String firstId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_user WHERE username=?", String.class, first.getUsername());
        String secondId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_user WHERE username=?", String.class, second.getUsername());
        MemberMeVO current = memberProfileService.getCurrent(firstId);
        assertThat(current.getMemberNo()).matches("SW[0-9A-F]{16}")
                .isNotEqualTo(memberProfileService.getCurrent(secondId).getMemberNo());
        memberProfileService.save(firstId, input("新昵称", 0));
        assertThat(memberProfileService.getCurrent(firstId).getMemberNo()).isEqualTo(current.getMemberNo());
        assertBusiness(() -> memberAccountService.register(first), MemberErrorCode.USERNAME_EXISTS);
    }

    /**
     * JPG PNG 按真实内容识别，缩小至五百一十二像素并去掉尾部附加内容
     */
    @Test
    void avatarIsDecodedResizedAndReencodedUsingRealFormat() throws Exception {
        for (String format : List.of("png", "jpg")) {
            String memberId = member();
            byte[] original = image(format, 1024, 256);
            ByteArrayOutputStream appended = new ByteArrayOutputStream();
            appended.write(original);
            appended.write("EXTRA_METADATA_SHOULD_DISAPPEAR".getBytes(StandardCharsets.UTF_8));
            MemberProfileSaveRequest input = input("  昵称  ", 0);
            input.setFile(new MockMultipartFile("file", "wrong.gif", "image/gif", appended.toByteArray()));
            MemberMeVO saved = memberProfileService.save(memberId, input);
            assertThat(saved.getNickname()).isEqualTo("昵称");
            assertThat(saved.getProfileVersion()).isEqualTo(1);
            assertThat(saved.getAvatarUrl()).isEqualTo("/api/h5/member/profile/avatar?v=1");
            byte[] content = memberProfileService.avatar(memberId).getContent();
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(content));
            assertThat(decoded.getWidth()).isEqualTo(512);
            assertThat(decoded.getHeight()).isEqualTo(128);
            assertThat(new String(content, StandardCharsets.ISO_8859_1)).doesNotContain("EXTRA_METADATA_SHOULD_DISAPPEAR");
            assertThat(memberProfileService.avatar(memberId).getContentType()).isEqualTo(format.equals("jpg") ? "image/jpeg" : "image/png");
        }
    }

    /**
     * 替换覆盖同一记录，删除只影响本人且未上传文件时保留头像
     */
    @Test
    void replacementAndRemovalMaintainOnePrivateCurrentAvatar() throws Exception {
        String owner = member();
        String other = member();
        for (String memberId : List.of(owner, other)) {
            MemberProfileSaveRequest input = input("初始", 0);
            input.setFile(file(image("png", 10, 10)));
            memberProfileService.save(memberId, input);
        }
        Long avatarId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_avatar WHERE member_id=?", Long.class, owner);
        MemberProfileSaveRequest replace = input("替换", 1);
        replace.setFile(file(image("jpg", 20, 10)));
        memberProfileService.save(owner, replace);
        assertThat(jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_avatar WHERE member_id=?", Long.class, owner)).isEqualTo(avatarId);
        assertThat(memberProfileService.save(owner, input("保留", 2)).getAvatarUrl()).endsWith("v=3");
        MemberProfileSaveRequest remove = input("删除", 3);
        remove.setRemoveAvatar(true);
        assertThat(memberProfileService.save(owner, remove).getAvatarUrl()).isEmpty();
        assertBusiness(() -> memberProfileService.avatar(owner), MemberErrorCode.AVATAR_NOT_FOUND);
        assertThat(memberProfileService.avatar(other).getContentType()).isEqualTo("image/png");
    }

    /**
     * 无效格式、超限文件、空文件及解码前超限尺寸都回滚昵称和补号
     */
    @Test
    void invalidAvatarsRollbackAllProfileChanges() throws Exception {
        byte[] hugeDimensions = image("png", 1, 1);
        // PNG IHDR 宽高位于固定头部，Reader 可在解码前读到异常尺寸
        hugeDimensions[16] = 0x7f;
        for (byte[] bytes : List.of(new byte[0], new byte[] {1, 2, 3}, new byte[2 * 1024 * 1024 + 1],
                image("gif", 10, 10), hugeDimensions)) {
            String memberId = member();
            MemberProfileSaveRequest input = input("不应保存", 0);
            input.setFile(file(bytes));
            assertBusiness(() -> memberProfileService.save(memberId, input), MemberErrorCode.AVATAR_INVALID);
            assertThat(jdbcTemplate.queryForObject("SELECT nickname FROM shiwu_member_user WHERE id=?", String.class, memberId)).isEqualTo("原昵称");
            assertThat(jdbcTemplate.queryForObject("SELECT member_no FROM shiwu_member_user WHERE id=?", String.class, memberId)).isNull();
            assertThat(jdbcTemplate.queryForObject("SELECT profile_version FROM shiwu_member_user WHERE id=?", Integer.class, memberId)).isZero();
        }
    }

    /**
     * 参数失败及文件删除冲突不改变数据库，最长昵称可保存
     */
    @Test
    void invalidRequestsFailAndNicknameBoundaryIsAccepted() throws Exception {
        String memberId = member();
        for (MemberProfileSaveRequest input : List.of(input(" ", 0), input("字".repeat(65), 0), input("昵称", -1))) {
            assertBusiness(() -> memberProfileService.save(memberId, input), MemberErrorCode.INVALID_REQUEST);
        }
        MemberProfileSaveRequest conflict = input("冲突", 0);
        conflict.setFile(file(image("png", 1, 1)));
        conflict.setRemoveAvatar(true);
        assertBusiness(() -> memberProfileService.save(memberId, conflict), MemberErrorCode.INVALID_REQUEST);
        assertThat(memberProfileService.save(memberId, input("字".repeat(64), 0)).getNickname()).hasSize(64);
        assertBusiness(() -> memberProfileService.getCurrent("0"), MemberErrorCode.MEMBER_NOT_FOUND);
    }

    /**
     * 两个并发旧版本仅一个成功，旧资料不能覆盖较新头像和昵称
     */
    @Test
    void concurrentStaleSavesSerializeOnMemberParent() throws Exception {
        String memberId = member();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> saveAfter(start, memberId, "第一设备"));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> saveAfter(start, memberId, "第二设备"));
        start.countDown();
        assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, 40006);
        assertThat(memberProfileService.getCurrent(memberId).getProfileVersion()).isEqualTo(1);
        assertBusiness(() -> memberProfileService.save(memberId, input("过期", 0)), MemberErrorCode.PROFILE_VERSION_CONFLICT);
    }

    /**
     * 外层事务失败使昵称版本与头像一起回滚
     */
    @Test
    void enclosingTransactionRollsBackNicknameVersionAndAvatarTogether() throws Exception {
        String memberId = member();
        MemberProfileSaveRequest input = input("事务回滚", 0);
        input.setFile(file(image("png", 10, 10)));
        assertThatThrownBy(() -> transactionTemplate.execute(status -> {
            memberProfileService.save(memberId, input);
            throw new IllegalStateException("test rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT profile_version FROM shiwu_member_user WHERE id=?", Integer.class, memberId)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_member_avatar WHERE member_id=?", Integer.class, memberId)).isZero();
    }

    /**
     * HTTP 读写强制认证和 CSRF，浮点版本及非法表单均拒绝
     */
    @Test
    void httpAuthenticationCsrfAndStrictMultipartValidation() throws Exception {
        Browser anonymous = browser();
        assertCode(anonymous.get("/api/h5/member/profile"), 401, 10002);
        assertCode(anonymous.get("/api/h5/member/profile/avatar?v=1"), 401, 10002);
        assertCode(anonymous.save("昵称", "0", null, null, ""), 403, 10010);
        assertCode(anonymous.save("昵称", "0", null, anonymous.csrf(), ""), 401, 10002);
        Browser owner = login(registration());
        assertCode(owner.save("昵称", "0", null, null, ""), 403, 10010);
        String token = owner.csrf();
        for (String version : List.of("0.5", "1.0", "-1", "", "2147483648")) {
            assertThat(assertCode(owner.save("昵称", version, null, token, ""), 400, 10000).toString())
                    .doesNotContain("java.lang", "Failed to convert");
        }
        assertCode(owner.save(" ", "0", null, token, ""), 400, 10000);
        assertCode(owner.save("字".repeat(65), "0", null, token, ""), 400, 10000);
        assertCode(owner.save("昵称", "0", image("png", 2, 2), token, field("removeAvatar", "true")), 200, 40004);
        assertCode(owner.save("昵称", "0", new byte[] {1, 2, 3}, token, ""), 200, 40007);
    }

    /**
     * 同账号另一设备从 DB 取得新资料且会话持续有效，伪造归属字段无法读取他人头像
     */
    @Test
    void httpCurrentDataAndAvatarAreSessionScopedAcrossExistingDevices() throws Exception {
        RegisterRequest registration = registration();
        Browser owner = login(registration);
        Browser device = loginExisting(registration);
        Browser other = login(registration());
        JSONObject initial = data(owner.get("/api/h5/member/profile"));
        String memberId = initial.getString("id");
        JSONObject otherData = data(other.get("/api/h5/member/profile"));
        JSONObject saved = assertCode(owner.save("设备新昵称", "0", image("png", 32, 20), owner.csrf(),
                field("memberId", otherData.getString("id")) + field("memberNo", "EVIL")), 200, 0).getJSONObject("data");
        assertThat(saved.getString("memberNo")).isEqualTo(initial.getString("memberNo"));
        JSONObject refreshed = data(device.get("/api/h5/auth/me"));
        assertThat(refreshed.getString("nickname")).isEqualTo("设备新昵称");
        assertThat(refreshed.getString("avatarUrl")).isEqualTo(saved.getString("avatarUrl"));
        assertThat(refreshed.getInt("profileVersion")).isEqualTo(1);
        assertThat(data(other.get("/api/h5/auth/me")).getString("avatarUrl")).isEmpty();
        assertCode(other.get(saved.getString("avatarUrl") + "&memberId=" + memberId), 200, 40008);
        HttpResponse<byte[]> avatar = device.client.send(HttpRequest.newBuilder(uri(saved.getString("avatarUrl"))).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(avatar.statusCode()).isEqualTo(200);
        assertThat(avatar.headers().firstValue("content-type")).contains("image/png");
        assertThat(avatar.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(ImageIO.read(new ByteArrayInputStream(avatar.body())).getWidth()).isEqualTo(32);
        assertCode(device.save("过期设备", "0", null, device.csrf(), ""), 200, 40006);
        assertThat(jdbcTemplate.queryForObject("SELECT auth_version FROM shiwu_member_user WHERE id=?", Long.class, memberId)).isZero();
        jdbcTemplate.update("UPDATE shiwu_member_user SET nickname='数据库最新' WHERE id=?", memberId);
        assertThat(data(owner.get("/api/h5/auth/me")).getString("nickname")).isEqualTo("数据库最新");
    }

    /**
     * 统一表单通过同一个请求保存头像昵称及联系资料，保持认证版本不变
     */
    @Test
    void httpUnifiedProfileSavesAllFieldsWithIndependentVersions() throws Exception {
        Browser owner = login(registration());
        JSONObject initial = data(owner.get("/api/h5/member/profile"));
        JSONObject saved = data(owner.save("统一资料", "0", image("png", 12, 8), owner.csrf(), contactFields("0")));
        assertThat(saved.getString("nickname")).isEqualTo("统一资料");
        assertThat(saved.getInt("profileVersion")).isEqualTo(1);
        assertThat(saved.has("email")).isFalse();
        JSONObject contact = data(owner.get("/api/h5/member/contact"));
        assertThat(contact.getString("email")).isEqualTo("unified@example.test");
        assertThat(contact.getString("phone")).isEqualTo("13900139000");
        assertThat(contact.getString("gender")).isEqualTo("FEMALE");
        assertThat(contact.getString("birthday")).isEqualTo("1999-02-03");
        assertThat(contact.getBoolean("emailNotificationEnabled")).isFalse();
        assertThat(contact.getInt("contactVersion")).isEqualTo(1);
        assertThat(memberProfileService.avatar(initial.getString("id")).getContentType()).isEqualTo("image/png");
        assertThat(jdbcTemplate.queryForObject("SELECT auth_version FROM shiwu_member_user WHERE id=?", Long.class,
                initial.getString("id"))).isZero();
    }

    /**
     * 任一资料版本冲突均不改变另一部分资料，已更新的头像也随事务回滚
     */
    @Test
    void httpUnifiedProfileVersionConflictsRollbackAllFields() throws Exception {
        Browser owner = login(registration());
        JSONObject saved = data(owner.save("已保存昵称", "0", image("png", 12, 8), owner.csrf(), contactFields("0")));
        String memberId = saved.getString("id");
        byte[] originalAvatar = memberProfileService.avatar(memberId).getContent();
        assertCode(owner.save("不应保存", "1", image("png", 24, 16), owner.csrf(),
                contactFields("0")), 200, 40010);
        assertCode(owner.save("不应保存", "0", null, owner.csrf(),
                contactFields("1").replace(" UNIFIED@example.test ", "another@example.test")), 200, 40006);
        JSONObject profile = data(owner.get("/api/h5/member/profile"));
        assertThat(profile.getString("nickname")).isEqualTo("已保存昵称");
        assertThat(profile.getInt("profileVersion")).isEqualTo(1);
        assertThat(memberProfileService.avatar(memberId).getContent()).isEqualTo(originalAvatar);
        JSONObject contact = data(owner.get("/api/h5/member/contact"));
        assertThat(contact.getString("email")).isEqualTo("unified@example.test");
        assertThat(contact.getInt("contactVersion")).isEqualTo(1);
    }

    /**
     * 嵌套联系资料沿用字段校验，无效输入不保存任何资料
     */
    @Test
    void httpUnifiedProfileRejectsInvalidNestedContactBeforeWriting() throws Exception {
        Browser owner = login(registration());
        JSONObject initial = data(owner.get("/api/h5/member/profile"));
        for (String invalid : List.of(
                contactFields("0").replace(" UNIFIED@example.test ", "invalid"),
                contactFields("0").replace(field("contact.phone", "13900139000"), ""),
                contactFields("0").replace("1999-02-03", "invalid-date"),
                contactFields("0").replace("1999-02-03", "2999-02-03"),
                contactFields("0.5"))) {
            assertCode(owner.save("不应保存", "0", image("png", 12, 8), owner.csrf(), invalid), 400, 10000);
        }
        assertThat(data(owner.get("/api/h5/member/profile")).getString("nickname")).isEqualTo(initial.getString("nickname"));
        assertThat(data(owner.get("/api/h5/member/profile")).getInt("profileVersion")).isZero();
        assertThat(data(owner.get("/api/h5/member/contact")).getInt("contactVersion")).isZero();
        String memberId = initial.getString("id");
        assertBusiness(() -> memberProfileService.avatar(memberId), MemberErrorCode.AVATAR_NOT_FOUND);
    }

    private String contactFields(String version) {
        return field("contact.email", " UNIFIED@example.test ") + field("contact.phone", "13900139000")
                + field("contact.gender", "FEMALE") + field("contact.birthday", "1999-02-03")
                + field("contact.emailNotificationEnabled", "false") + field("contact.contactVersion", version);
    }

    private String member() {
        String id = Long.toString(IdGenerator.nextId());
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username,nickname) VALUES(?,?,?)", id, "profile_" + id, "原昵称");
        return id;
    }

    private MemberProfileSaveRequest input(String nickname, int version) {
        MemberProfileSaveRequest input = new MemberProfileSaveRequest();
        input.setNickname(nickname);
        input.setProfileVersion(version);
        return input;
    }

    private RegisterRequest registration() {
        RegisterRequest input = new RegisterRequest();
        input.setEmail("fixture@example.test");
        input.setPhone("13800138000");
        input.setGender("UNDISCLOSED");
        input.setBirthday(LocalDate.of(2000, 1, 1));
        input.setUsername("profile_" + IdGenerator.nextId());
        input.setPassword(UUID.randomUUID().toString());
        input.setNickname("注册昵称");
        return input;
    }

    private MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "avatar.png", "image/png", bytes);
    }

    private byte[] image(String format, int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, output)).isTrue();
        return output.toByteArray();
    }

    private void assertBusiness(Runnable action, MemberErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }

    private MemberMeVO currentAfter(CountDownLatch start, String memberId) {
        await(start);
        return memberProfileService.getCurrent(memberId);
    }

    private int saveAfter(CountDownLatch start, String memberId, String nickname) {
        await(start);
        try {
            memberProfileService.save(memberId, input(nickname, 0));
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private Browser login(RegisterRequest input) throws Exception {
        Browser browser = browser();
        assertCode(browser.json("/api/h5/auth/register", input, browser.csrf()), 200, 0);
        assertCode(browser.json("/api/h5/auth/login", input, browser.csrf()), 200, 0);
        return browser;
    }

    private Browser loginExisting(RegisterRequest input) throws Exception {
        Browser browser = browser();
        assertCode(browser.json("/api/h5/auth/login", input, browser.csrf()), 200, 0);
        return browser;
    }

    private Browser browser() {
        Browser browser = new Browser();
        browsers.add(browser);
        return browser;
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private JSONObject data(HttpResponse<String> response) throws Exception {
        return assertCode(response, 200, 0).getJSONObject("data");
    }

    private JSONObject assertCode(HttpResponse<String> response, int status, int code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JSONObject body = new JSONObject(response.body());
        assertThat(body.getInt("code")).as(response.body()).isEqualTo(code);
        return body;
    }

    private String field(String name, String value) {
        return "--profile-boundary\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n";
    }

    /**
     * 使用真实 Cookie 和 CSRF 进行 HTTP 测试，不打印会话内容
     */
    private class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        private HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        private String csrf() throws Exception {
            return data(get("/api/h5/auth/csrf")).getString("token");
        }

        private HttpResponse<String> json(String path, RegisterRequest input, String token) throws Exception {
            String body = new JSONObject().put("username", input.getUsername()).put("password", input.getPassword())
                    .put("nickname", input.getNickname()).put("email", input.getEmail()).put("phone", input.getPhone())
                    .put("gender", input.getGender()).put("birthday", input.getBirthday().toString()).toString();
            return client.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                    .header("X-CSRF-TOKEN", token).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        }

        private HttpResponse<String> save(String nickname, String version, byte[] file, String token, String extra) throws Exception {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write((field("nickname", nickname) + field("profileVersion", version) + extra).getBytes(StandardCharsets.UTF_8));
            if (file != null) {
                body.write("--profile-boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"avatar.png\"\r\nContent-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                body.write(file);
                body.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            body.write("--profile-boundary--\r\n".getBytes(StandardCharsets.UTF_8));
            HttpRequest.Builder request = HttpRequest.newBuilder(uri("/api/h5/member/profile/save"))
                    .header("Content-Type", "multipart/form-data; boundary=profile-boundary");
            if (token != null) {
                request.header("X-CSRF-TOKEN", token);
            }
            return client.send(request.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
