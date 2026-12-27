package com.shiwu.mall.notification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberContactSaveRequest;
import com.shiwu.mall.member.dto.request.RegisterRequest;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.service.MemberAccountService;
import com.shiwu.mall.member.service.MemberContactService;
import com.shiwu.mall.member.service.MemberManagementService;
import com.shiwu.mall.notification.dto.request.NotificationQueryRequest;
import com.shiwu.mall.notification.dto.vo.NotificationPageVO;
import com.shiwu.mall.notification.exception.NotificationErrorCode;
import com.shiwu.mall.notification.mapper.NotificationMapper;
import com.shiwu.mall.notification.service.NotificationDeliveryWorker;
import com.shiwu.mall.notification.service.NotificationService;
import com.shiwu.mall.order.dto.request.OrderShipRequest;
import com.shiwu.mall.order.service.OrderLifecycleService;
import com.shiwu.mall.refund.dto.request.RefundApplyRequest;
import com.shiwu.mall.refund.dto.request.RefundReviewRequest;
import com.shiwu.mall.refund.service.RefundService;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 使用正式SQL和Mapper验证通知事务、归属、租约、重试与联系资料
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.notification.enabled=true", "app.notification.worker-enabled=false", "app.payment.mock-enabled=true",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/refund_schema.sql,classpath:db/notification_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql"
})
@Import(NotificationIntegrationTests.MailConfiguration.class)
class NotificationIntegrationTests {

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationDeliveryWorker notificationDeliveryWorker;
    @Autowired private NotificationMapper notificationMapper;
    @Autowired private OrderLifecycleService orderLifecycleService;
    @Autowired private RefundService refundService;
    @Autowired private MemberContactService memberContactService;
    @Autowired private MemberAccountService memberAccountService;
    @Autowired private MemberManagementService memberManagementService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private Validator validator;
    @Autowired private JavaMailSender javaMailSender;

    /**
     * 测试夹具仅构造本次独立数据
     */
    @Autowired private JdbcTemplate jdbcTemplate;

    /**
     * 使用真实MIME对象而非空mock验证固定Message-ID及事务边界
     */
    @BeforeEach
    void mail() throws Exception {
        reset(javaMailSender);
        when(javaMailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            MimeMessage message = invocation.getArgument(0);
            message.saveChanges();
            assertThat(message.getMessageID()).endsWith("@shiwu.notification>");
            assertThat(message.getContent().toString()).contains("站内订单详情");
            return null;
        }).when(javaMailSender).send(any(MimeMessage.class));
    }

    /**
     * 发货实际变化才写消息，重复请求幂等，事务回滚不留下消息或投递
     */
    @Test
    void shippingCommitsAndRollsBackWithMessage() {
        String member = member(true);
        String order = order(member);
        orderLifecycleService.ship(ship(order), "test-admin");
        orderLifecycleService.ship(ship(order), "test-admin");
        assertThat(notificationService.unreadCount(member)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_notification_delivery WHERE message_id IN (SELECT id FROM shiwu_notification_message WHERE order_id=?)", order)).isEqualTo(1);
        String rollbackOrder = order(member);
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).execute(status -> {
            orderLifecycleService.ship(ship(rollbackOrder), "test-admin");
            throw new IllegalStateException("test rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(count("SELECT COUNT(*) FROM shiwu_notification_message WHERE order_id=?", rollbackOrder)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_order_info WHERE id=?", String.class, rollbackOrder)).isEqualTo("PENDING_SHIPMENT");
    }

    /**
     * 单一QQ发件箱接受不同服务商收件邮箱，测试使用MIME传输替身不外发
     */
    @Test
    void oneQqSenderSupportsDifferentRecipientDomains() throws Exception {
        String originalFrom = (String) ReflectionTestUtils.getField(notificationDeliveryWorker, "from");
        List<String> domains = List.of("qq.com", "163.com", "gmail.com", "example.org");
        ReflectionTestUtils.setField(notificationDeliveryWorker, "from", "sender@qq.com");
        try {
            for (String domain : domains) {
                RegisterRequest registration = new RegisterRequest();
                registration.setUsername("recipient_" + id());
                registration.setPassword("TestOnlyPassword!23");
                registration.setEmail("receiver@" + domain);
                registration.setPhone("13800138000");
                registration.setGender("UNDISCLOSED");
                registration.setBirthday(LocalDate.of(2000, 1, 1));
                assertThat(validator.validate(registration)).isEmpty();
                memberAccountService.register(registration);
                String memberId = jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_user WHERE username=?", String.class, registration.getUsername());
                assertThat(memberContactService.current(memberId).getEmail()).isEqualTo("receiver@" + domain);
                String orderId = order(memberId);
                orderLifecycleService.ship(ship(orderId), "test-admin");
                String deliveryId = jdbcTemplate.queryForObject("SELECT d.id FROM shiwu_notification_delivery d JOIN shiwu_notification_message m ON m.id=d.message_id WHERE m.order_id=?", String.class, orderId);
                jdbcTemplate.update("UPDATE shiwu_notification_delivery SET next_attempt_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(2), deliveryId);
                assertThat(notificationDeliveryWorker.processOne(deliveryId)).isTrue();
                assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_notification_delivery WHERE id=?", String.class, deliveryId)).isEqualTo("SENT");
            }
            ArgumentCaptor<MimeMessage> messageCaptor = ArgumentCaptor.forClass(MimeMessage.class);
            verify(javaMailSender, times(domains.size())).send(messageCaptor.capture());
            for (int index = 0; index < domains.size(); index++) {
                MimeMessage message = messageCaptor.getAllValues().get(index);
                assertThat(message.getFrom()[0].toString()).isEqualTo("sender@qq.com");
                assertThat(message.getAllRecipients()[0].toString()).isEqualTo("receiver@" + domains.get(index));
            }
        } finally {
            ReflectionTestUtils.setField(notificationDeliveryWorker, "from", originalFrom);
        }
    }

    /**
     * 拒绝后重申请每轮独立事件，审核重放不重复，正文不带私密原因
     */
    @Test
    void refundRoundsProduceIndependentSafeMessages() {
        String member = member(true);
        String order = order(member);
        String product = id();
        String sku = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,name) VALUES(?,?)", product, "测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,stock) VALUES(?,?,1)", sku, product);
        jdbcTemplate.update("INSERT INTO shiwu_inventory_reservation(id,order_id,product_id,sku_id,quantity,status) VALUES(?,?,?,?,1,'CONFIRMED')", id(), order, product, sku);
        RefundApplyRequest apply = new RefundApplyRequest();
        apply.setOrderId(order);
        apply.setReason("private-refund-reason");
        String refund = refundService.apply(member, apply);
        RefundReviewRequest review = review(refund, false, 0);
        refundService.review(review, "test-admin");
        refundService.review(review, "test-admin");
        refundService.apply(member, apply);
        refundService.review(review(refund, true, 1), "test-admin");
        refundService.review(review(refund, true, 1), "test-admin");
        NotificationPageVO page = notificationService.page(member, new NotificationQueryRequest());
        assertThat(page.getTotal()).isEqualTo(2);
        assertThat(page.getRecords()).extracting(record -> record.getType()).containsExactlyInAnyOrder("REFUND_REJECTED", "REFUND_APPROVED");
        assertThat(page.getRecords()).allSatisfy(record -> assertThat(record.getContent()).doesNotContain("private-refund-reason", "private-review-reason"));
    }

    /**
     * 已读及全部已读幂等，只能操作本人消息，未知及他人同一错误
     */
    @Test
    void ownershipUnreadAndReadAreIsolated() {
        String owner = member(true);
        String other = member(true);
        orderLifecycleService.ship(ship(order(owner)), "test-admin");
        orderLifecycleService.ship(ship(order(owner)), "test-admin");
        String message = notificationService.page(owner, new NotificationQueryRequest()).getRecords().get(0).getId();
        assertThat(notificationService.page(other, new NotificationQueryRequest()).getTotal()).isZero();
        assertNotificationMissing(() -> notificationService.read(other, message));
        assertNotificationMissing(() -> notificationService.read(other, id()));
        notificationService.read(owner, message);
        notificationService.read(owner, message);
        assertThat(notificationService.unreadCount(owner)).isEqualTo(1);
        NotificationQueryRequest unread = new NotificationQueryRequest();
        unread.setUnreadOnly(true);
        assertThat(notificationService.page(owner, unread).getTotal()).isEqualTo(1);
        notificationService.readAll(owner);
        notificationService.readAll(owner);
        assertThat(notificationService.unreadCount(owner)).isZero();
    }

    /**
     * 同一任务竞争只有一个租约，邮件不在事务内执行
     */
    @Test
    void concurrentWorkerClaimsOnlyOnce() throws Exception {
        String delivery = delivery(member(true));
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            sending.countDown();
            assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(javaMailSender).send(any(MimeMessage.class));
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(() -> notificationDeliveryWorker.processOne(delivery));
        assertThat(sending.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(notificationDeliveryWorker.processOne(delivery)).isFalse();
        release.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isTrue();
        verify(javaMailSender, times(1)).send(any(MimeMessage.class));
        assertThat(status(delivery)).isEqualTo("SENT");
    }

    /**
     * 过期租约可恢复，旧令牌不能确认新的租约
     */
    @Test
    void expiredLeaseAndTokenFencingWork() {
        String delivery = delivery(member(true));
        LocalDateTime time = LocalDateTime.now(ZoneOffset.UTC);
        assertThat(notificationMapper.claim(delivery, "old-token", time, time.minusSeconds(1))).isEqualTo(1);
        assertThat(notificationMapper.claim(delivery, "new-token", time, time.plusMinutes(2))).isEqualTo(1);
        assertThat(notificationMapper.complete(delivery, "old-token", "SENT", "", null)).isZero();
        jdbcTemplate.update("UPDATE shiwu_notification_delivery SET lease_until=? WHERE id=?", time.minusSeconds(1), delivery);
        assertThat(notificationDeliveryWorker.processOne(delivery)).isTrue();
        assertThat(status(delivery)).isEqualTo("SENT");
        verify(javaMailSender, times(1)).send(any(MimeMessage.class));
    }

    /**
     * 第五次崩溃租约过期可收敛失败，人工仅允许重试失败任务
     */
    @Test
    void exhaustedExpiredLeaseBecomesFailedAndCanRetry() {
        String delivery = delivery(member(true));
        jdbcTemplate.update("UPDATE shiwu_notification_delivery SET status='SENDING',attempts=5,lease_token='expired',lease_until=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(3), delivery);
        notificationDeliveryWorker.processOne(delivery);
        assertThat(status(delivery)).isEqualTo("FAILED");
        verify(javaMailSender, times(0)).send(any(MimeMessage.class));
        notificationService.retry(delivery, "test-admin");
        assertThat(status(delivery)).isEqualTo("PENDING");
        assertThatThrownBy(() -> notificationService.retry(delivery, "test-admin")).isInstanceOf(BusinessException.class);
        jdbcTemplate.update("UPDATE shiwu_notification_delivery SET next_attempt_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), delivery);
        notificationDeliveryWorker.processOne(delivery);
        assertThat(status(delivery)).isEqualTo("SENT");
        assertThatThrownBy(() -> notificationService.retry(delivery, "test-admin")).isInstanceOf(BusinessException.class);
    }

    /**
     * 失败延迟重试最多五次，不泄露SMTP异常原文
     */
    @Test
    void failuresBackOffAndStopAfterFiveAttempts() {
        String delivery = delivery(member(true));
        doThrow(new MailSendException("sensitive-smtp-address@example.test")).when(javaMailSender).send(any(MimeMessage.class));
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThat(notificationDeliveryWorker.processOne(delivery)).isTrue();
            assertThat(status(delivery)).isEqualTo(attempt == 5 ? "FAILED" : "PENDING");
            if (attempt < 5) {
                assertThat(notificationDeliveryWorker.processOne(delivery)).isFalse();
                jdbcTemplate.update("UPDATE shiwu_notification_delivery SET next_attempt_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), delivery);
            }
        }
        assertThat(notificationDeliveryWorker.processOne(delivery)).isFalse();
        verify(javaMailSender, times(5)).send(any(MimeMessage.class));
        assertThat(jdbcTemplate.queryForObject("SELECT last_error FROM shiwu_notification_delivery WHERE id=?", String.class, delivery)).isEqualTo("MailSendException");
    }

    /**
     * 发送前重新检查退订、禁用、邮箱变更，保留站内通知
     */
    @Test
    void unavailableRecipientsAreSkippedWithoutLosingMessages() {
        for (String changed : new String[]{"email_notification_enabled=0", "status=0", "email='changed@example.test'"}) {
            String member = member(true);
            String delivery = delivery(member);
            jdbcTemplate.update("UPDATE shiwu_member_user SET " + changed + " WHERE id=?", member);
            notificationDeliveryWorker.processOne(delivery);
            assertThat(status(delivery)).isEqualTo("SKIPPED");
            assertThat(notificationService.unreadCount(member)).isEqualTo(1);
        }
        String optedOut = member(false);
        assertThat(status(delivery(optedOut))).isEqualTo("SKIPPED");
        assertThat(notificationService.unreadCount(optedOut)).isEqualTo(1);
        verify(javaMailSender, times(0)).send(any(MimeMessage.class));
    }

    /**
     * 注册必填及生日边界校验，保存联系资料使用独立版本并脱敏管理输出
     */
    @Test
    void contactValidationNormalizationAndVersionAreIndependent() {
        RegisterRequest registration = new RegisterRequest();
        registration.setUsername("contact_" + id());
        registration.setPassword("TestOnlyPassword!23");
        assertThat(validator.validate(registration)).isNotEmpty();
        registration.setEmail(" Contact@Example.Test ");
        registration.setPhone(" 13800138000 ");
        registration.setGender("UNDISCLOSED");
        registration.setBirthday(LocalDate.of(2000, 1, 1));
        assertThat(validator.validate(registration)).isEmpty();
        registration.setBirthday(LocalDate.of(1899, 12, 31));
        assertThat(validator.validate(registration)).isNotEmpty();
        registration.setBirthday(LocalDate.now().plusDays(2));
        assertThat(validator.validate(registration)).isNotEmpty();
        registration.setBirthday(LocalDate.of(2000, 1, 1));
        memberAccountService.register(registration);
        String member = jdbcTemplate.queryForObject("SELECT id FROM shiwu_member_user WHERE username=?", String.class, registration.getUsername());
        assertThat(memberContactService.current(member).getEmail()).isEqualTo("contact@example.test");
        MemberContactSaveRequest input = new MemberContactSaveRequest();
        input.setEmail(" Updated@Example.Test ");
        input.setPhone("13800138001");
        input.setGender("FEMALE");
        input.setBirthday(LocalDate.of(1999, 12, 31));
        input.setEmailNotificationEnabled(false);
        input.setContactVersion(0);
        assertThat(memberContactService.save(member, input).getContactVersion()).isEqualTo(1);
        assertThatThrownBy(() -> memberContactService.save(member, input)).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.CONTACT_VERSION_CONFLICT));
        assertThat(jdbcTemplate.queryForObject("SELECT profile_version FROM shiwu_member_user WHERE id=?", Integer.class, member)).isZero();
        assertThat(memberManagementService.detail(member).getEmailMasked()).isEqualTo("u***@example.test");
        assertThat(memberManagementService.detail(member).getPhoneMasked()).isEqualTo("138****8001");
        assertThat(memberManagementService.detail(member).getGenderDesc()).isEqualTo("女");
        assertThat(memberManagementService.detail(member).getBirthday()).isEqualTo("1999-12-31");
        assertThat(memberContactService.current(member(true)).getBirthday()).isEmpty();
    }

    /**
     * 批次大小使用配置且下界保护，不一次吞吐全部积压任务
     */
    @Test
    void batchSizeIsConfigurableAndBounded() {
        for (int index = 0; index < 3; index++) {
            delivery(member(true));
        }
        ReflectionTestUtils.setField(notificationDeliveryWorker, "batchSize", 2);
        try {
            assertThat(notificationDeliveryWorker.processBatch()).isEqualTo(2);
            verify(javaMailSender, times(2)).send(any(MimeMessage.class));
            ReflectionTestUtils.setField(notificationDeliveryWorker, "batchSize", 0);
            assertThat(notificationDeliveryWorker.processBatch()).isEqualTo(1);
            verify(javaMailSender, times(3)).send(any(MimeMessage.class));
        } finally {
            ReflectionTestUtils.setField(notificationDeliveryWorker, "batchSize", 50);
        }
    }

    /**
     * 相同联系资料版本并发提交只有一次成功，不影响昵称头像版本
     */
    @Test
    void contactConcurrentSaveRejectsStaleVersion() throws Exception {
        String member = member(true);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(() -> contactSave(member, start));
        CompletableFuture<Boolean> second = CompletableFuture.supplyAsync(() -> contactSave(member, start));
        start.countDown();
        assertThat(List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        assertThat(memberContactService.current(member).getContactVersion()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT profile_version FROM shiwu_member_user WHERE id=?", Integer.class, member)).isZero();
    }

    private boolean contactSave(String member, CountDownLatch start) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("test timeout");
            }
            MemberContactSaveRequest input = new MemberContactSaveRequest();
            input.setEmail("contact@example.test");
            input.setPhone("13800138000");
            input.setGender("UNDISCLOSED");
            input.setBirthday(LocalDate.of(2000, 1, 1));
            input.setContactVersion(0);
            memberContactService.save(member, input);
            return true;
        } catch (BusinessException exception) {
            assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.CONTACT_VERSION_CONFLICT);
            return false;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private String member(boolean enabled) {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username,email,email_notification_enabled,status) VALUES(?,?,?,?,1)", id, "n_" + id, "test-" + id + "@example.test", enabled);
        return id;
    }

    private String order(String member) {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_order_info(id,order_no,member_id,request_key,status,pay_amount,paid_time) VALUES(?,?,?,?, 'PENDING_SHIPMENT',100,CURRENT_TIMESTAMP)", id, "NO" + id, member, id);
        return id;
    }

    private OrderShipRequest ship(String order) {
        OrderShipRequest ship = new OrderShipRequest();
        ship.setId(order);
        ship.setCarrier("测试物流");
        ship.setTrackingNo("TRACK" + order);
        return ship;
    }

    private RefundReviewRequest review(String refund, boolean approved, int version) {
        RefundReviewRequest review = new RefundReviewRequest();
        review.setId(refund);
        review.setApproved(approved);
        review.setVersion(version);
        review.setReviewReason("private-review-reason");
        return review;
    }

    private String delivery(String member) {
        String order = order(member);
        orderLifecycleService.ship(ship(order), "test-admin");
        String delivery = jdbcTemplate.queryForObject("SELECT d.id FROM shiwu_notification_delivery d JOIN shiwu_notification_message m ON m.id=d.message_id WHERE m.order_id=?", String.class, order);
        jdbcTemplate.update("UPDATE shiwu_notification_delivery SET next_attempt_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), delivery);
        return delivery;
    }

    private String status(String delivery) {
        return jdbcTemplate.queryForObject("SELECT status FROM shiwu_notification_delivery WHERE id=?", String.class, delivery);
    }

    private long count(String sql, String id) {
        return jdbcTemplate.queryForObject(sql, Long.class, id);
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private void assertNotificationMissing(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(NotificationErrorCode.NOT_FOUND));
    }

    /**
     * 本专项不依赖SMTP服务，保留真实MIME构造与发送入口
     */
    @TestConfiguration
    static class MailConfiguration {

        /**
         * 提供可控制失败和并发的邮件传输边界
         */
        @Bean
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }
    }
}
