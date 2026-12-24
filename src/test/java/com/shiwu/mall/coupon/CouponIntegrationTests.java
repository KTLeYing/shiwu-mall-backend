package com.shiwu.mall.coupon;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.coupon.controller.admin.AdminCouponController;
import com.shiwu.mall.coupon.dto.request.CouponGrantRequest;
import com.shiwu.mall.coupon.dto.request.CouponQueryRequest;
import com.shiwu.mall.coupon.dto.request.CouponSaveRequest;
import com.shiwu.mall.coupon.dto.request.CouponStatusRequest;
import com.shiwu.mall.coupon.exception.CouponErrorCode;
import com.shiwu.mall.coupon.service.CouponService;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.service.MemberAddressService;
import com.shiwu.mall.order.dto.request.OrderCheckoutRequest;
import com.shiwu.mall.order.dto.request.OrderItemRequest;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.order.service.OrderLifecycleService;
import com.shiwu.mall.payment.dto.request.MockPaymentRequest;
import com.shiwu.mall.payment.service.PaymentService;
import com.shiwu.mall.refund.dto.request.RefundApplyRequest;
import com.shiwu.mall.refund.dto.request.RefundReviewRequest;
import com.shiwu.mall.refund.service.RefundService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用正式 Mapper 与真实事务验证发放竞争、订单优惠及生命周期回滚
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.payment.mock-enabled=true",
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/payment_schema.sql,classpath:db/refund_schema.sql,classpath:db/coupon_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/trade_init.sql,classpath:db/refund_init.sql,classpath:db/coupon_init.sql"
})
class CouponIntegrationTests {

    @Autowired
    private CouponService couponService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderLifecycleService orderLifecycleService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private RefundService refundService;
    @Autowired
    private MemberAddressService memberAddressService;
    @Autowired
    private AdminCouponController adminCouponController;
    /**
     * 测试夹具直接构造边界数据和检查事务持久结果
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 清理测试线程权限上下文
     */
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 同会员前后台同时发放只生成一条记录，停用到期后重放仍返回原券
     */
    @Test
    void duplicateClaimAndGrantAreIdempotentEvenAfterDisableAndExpiry() throws Exception {
        String memberId = member();
        String templateId = template(1);
        CouponGrantRequest grant = grant(memberId, templateId);
        assertThat(race(() -> couponService.claim(memberId, templateId), () -> couponService.grant(grant, "test-admin"))).containsOnly(0);
        String couponId = couponService.claim(memberId, templateId);
        assertThat(couponService.grant(grant, "test-admin")).isEqualTo(couponId);
        assertThat(issued(templateId)).isEqualTo(1);
        assertThat(couponService.center(memberId).stream().filter(item -> item.getId().equals(templateId)).findFirst().orElseThrow().getClaimed()).isTrue();
        status(templateId, 0);
        assertThat(couponService.mine(memberId).get(0).getStatus()).isEqualTo("DISABLED");
        jdbcTemplate.update("UPDATE shiwu_coupon_template SET end_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), templateId);
        assertThat(couponService.claim(memberId, templateId)).isEqualTo(couponId);
        assertThat(couponService.grant(grant, "test-admin")).isEqualTo(couponId);
        assertThat(issued(templateId)).isEqualTo(1);
        status(templateId, 1);
        assertThat(couponService.mine(memberId).get(0).getStatus()).isEqualTo("EXPIRED");
    }

    /**
     * 不同会员争抢最后一张券只成功一人，不持有不存在行的间隙锁
     */
    @Test
    void capacityIsEnforcedAcrossConcurrentMembers() throws Exception {
        String templateId = template(1);
        String first = member();
        String second = member();
        List<Integer> results = race(() -> couponService.claim(first, templateId), () -> couponService.claim(second, templateId));
        assertThat(results).containsExactlyInAnyOrder(0, CouponErrorCode.SOLD_OUT.getCode());
        assertThat(issued(templateId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_coupon_member WHERE template_id=?", Long.class, templateId)).isEqualTo(1);
    }

    /**
     * 试算和下单均校验归属、门槛、停用、尚未开始和过期
     */
    @Test
    void ownershipThresholdAndEffectiveRangeAreValidated() {
        Fixture fixture = fixture();
        String templateId = template(5);
        String couponId = couponService.claim(fixture.memberId(), templateId);
        assertCode(() -> couponService.quote(member(), couponId, 2598, false), CouponErrorCode.NOT_FOUND);
        assertCode(() -> couponService.quote(fixture.memberId(), couponId, 999, false), CouponErrorCode.THRESHOLD_NOT_MET);
        status(templateId, 0);
        assertCode(() -> couponService.quote(fixture.memberId(), couponId, 2598, true), CouponErrorCode.UNAVAILABLE);
        assertCode(() -> couponService.claim(member(), templateId), CouponErrorCode.UNAVAILABLE);
        status(templateId, 1);
        jdbcTemplate.update("UPDATE shiwu_coupon_template SET start_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).plusMinutes(2), templateId);
        assertCode(() -> couponService.quote(fixture.memberId(), couponId, 2598, false), CouponErrorCode.UNAVAILABLE);
        assertThat(couponService.mine(fixture.memberId()).get(0).getStatus()).isEqualTo("NOT_STARTED");
        jdbcTemplate.update("UPDATE shiwu_coupon_template SET start_time=?,end_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusDays(2), LocalDateTime.now(ZoneOffset.UTC).minusDays(1), templateId);
        assertCode(() -> couponService.quote(fixture.memberId(), couponId, 2598, true), CouponErrorCode.UNAVAILABLE);
        assertThat(couponService.center(fixture.memberId())).noneMatch(item -> item.getId().equals(templateId));
    }

    /**
     * 服务端保存优惠快照，同幂等键重放优先，换券或去券拒绝
     */
    @Test
    void orderRecomputesAmountAndFingerprintIncludesCoupon() {
        Fixture fixture = fixture();
        String templateId = template(5);
        String couponId = couponService.claim(fixture.memberId(), templateId);
        fixture.checkout().setCouponId(couponId);
        fixture.checkout().setExpectedAmount(2598L);
        assertThat(orderService.preview(fixture.memberId(), fixture.checkout()).getPayAmount()).isEqualTo(2398);
        assertCode(() -> orderService.create(fixture.memberId(), fixture.checkout()), OrderErrorCode.PRICE_CHANGED);
        assertThat(couponState(couponId)).isEqualTo("AVAILABLE");
        fixture.checkout().setExpectedAmount(2398L);
        String orderId = orderService.create(fixture.memberId(), fixture.checkout());
        var orderVO = orderService.detail(fixture.memberId(), orderId);
        assertThat(orderVO.getCouponId()).isEqualTo(couponId);
        assertThat(orderVO.getCouponName()).isEqualTo("满十分减两分" );
        assertThat(orderVO.getDiscountAmount()).isEqualTo(200);
        assertThat(orderVO.getPayAmount()).isEqualTo(2398);
        assertThat(orderVO.getTotalAmount()).isEqualTo(2598);
        assertThat(couponState(couponId)).isEqualTo("LOCKED");
        status(templateId, 0);
        assertThat(orderService.create(fixture.memberId(), fixture.checkout())).isEqualTo(orderId);
        String other = couponService.claim(fixture.memberId(), template(1));
        fixture.checkout().setCouponId(other);
        assertCode(() -> orderService.create(fixture.memberId(), fixture.checkout()), OrderErrorCode.REQUEST_CONFLICT);
        fixture.checkout().setCouponId(null);
        assertCode(() -> orderService.create(fixture.memberId(), fixture.checkout()), OrderErrorCode.REQUEST_CONFLICT);
    }

    /**
     * 同会员同一券竞争两张订单只能锁给一个订单
     */
    @Test
    void oneCouponCannotBackTwoConcurrentOrders() throws Exception {
        Fixture fixture = fixture();
        String couponId = couponService.claim(fixture.memberId(), template(5));
        fixture.checkout().setCouponId(couponId);
        fixture.checkout().setExpectedAmount(2398L);
        OrderCheckoutRequest other = checkout(fixture.memberId(), fixture.skuId(), fixture.checkout().getAddressId());
        other.setCouponId(couponId);
        other.setExpectedAmount(2398L);
        assertThat(race(() -> orderService.create(fixture.memberId(), fixture.checkout()), () -> orderService.create(fixture.memberId(), other)))
                .containsExactlyInAnyOrder(0, CouponErrorCode.STATE_CONFLICT.getCode());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", Long.class, fixture.memberId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(7);
    }

    /**
     * 取消释放且重复取消不重放，超时关闭也释放，即使模板已经过期
     */
    @Test
    void cancellationAndTimeoutReleaseCouponExactlyOnce() {
        Fixture fixture = fixture();
        String templateId = template(5);
        String couponId = couponService.claim(fixture.memberId(), templateId);
        fixture.checkout().setCouponId(couponId);
        fixture.checkout().setExpectedAmount(2398L);
        String orderId = orderService.create(fixture.memberId(), fixture.checkout());
        orderService.cancel(fixture.memberId(), orderId);
        orderService.cancel(fixture.memberId(), orderId);
        assertThat(couponState(couponId)).isEqualTo("AVAILABLE");
        fixture.checkout().setRequestKey(UUID.randomUUID().toString());
        String next = orderService.create(fixture.memberId(), fixture.checkout());
        jdbcTemplate.update("UPDATE shiwu_order_info SET expires_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), next);
        jdbcTemplate.update("UPDATE shiwu_coupon_template SET end_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), templateId);
        assertThat(orderLifecycleService.closeExpired(next)).isTrue();
        assertThat(orderLifecycleService.closeExpired(next)).isFalse();
        assertThat(couponState(couponId)).isEqualTo("AVAILABLE");
        assertThat(couponService.mine(fixture.memberId()).get(0).getStatus()).isEqualTo("EXPIRED");
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(9);
    }

    /**
     * 已建订单在模板停用过期后仍可支付，退款金额取实付且已核销券不退
     */
    @Test
    void paymentHonorsSnapshotAfterDisableExpiryAndRefundDoesNotReturnCoupon() {
        Fixture fixture = fixture();
        String templateId = template(5);
        String couponId = couponService.claim(fixture.memberId(), templateId);
        fixture.checkout().setCouponId(couponId);
        fixture.checkout().setExpectedAmount(2398L);
        String orderId = orderService.create(fixture.memberId(), fixture.checkout());
        status(templateId, 0);
        jdbcTemplate.update("UPDATE shiwu_coupon_template SET end_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), templateId);
        assertThat(paymentService.mock(fixture.memberId(), payment(orderId)).getAmount()).isEqualTo(2398);
        paymentService.mock(fixture.memberId(), payment(orderId));
        assertThat(couponState(couponId)).isEqualTo("USED");
        RefundApplyRequest apply = new RefundApplyRequest();
        apply.setOrderId(orderId);
        apply.setReason("整单退款");
        String refundId = refundService.apply(fixture.memberId(), apply);
        RefundReviewRequest review = new RefundReviewRequest();
        review.setId(refundId);
        review.setVersion(0);
        review.setApproved(true);
        review.setReviewReason("同意");
        refundService.review(review, "test-admin");
        assertThat(refundService.byOrder(fixture.memberId(), orderId).getAmount()).isEqualTo(2398);
        assertThat(couponState(couponId)).isEqualTo("USED");
        assertThat(couponService.mine(fixture.memberId()).get(0).getStatus()).isEqualTo("USED");
    }

    /**
     * 券行绑定异常时支付、取消和超时状态库存全部回滚
     */
    @Test
    void staleCouponStateRollsBackOrderInventoryAndPayment() {
        Fixture fixture = fixture();
        String couponId = couponService.claim(fixture.memberId(), template(5));
        fixture.checkout().setCouponId(couponId);
        fixture.checkout().setExpectedAmount(2398L);
        String orderId = orderService.create(fixture.memberId(), fixture.checkout());
        jdbcTemplate.update("UPDATE shiwu_coupon_member SET order_id=1 WHERE id=?", couponId);
        assertCode(() -> paymentService.mock(fixture.memberId(), payment(orderId)), CouponErrorCode.STATE_CONFLICT);
        assertCode(() -> orderService.cancel(fixture.memberId(), orderId), CouponErrorCode.STATE_CONFLICT);
        jdbcTemplate.update("UPDATE shiwu_order_info SET expires_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), orderId);
        assertCode(() -> orderLifecycleService.closeExpired(orderId), CouponErrorCode.STATE_CONFLICT);
        assertThat(orderService.detail(fixture.memberId(), orderId).getStatus()).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(7);
        assertThat(jdbcTemplate.queryForObject("SELECT reserved_stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_payment_record WHERE order_id=?", Long.class, orderId)).isZero();
    }

    /**
     * 升级后无券请求保持旧摘要格式，已有订单可以继续重试
     */
    @Test
    void noCouponFingerprintRemainsCompatibleWithHistoricalOrders() throws Exception {
        Fixture fixture = fixture();
        String orderId = orderService.create(fixture.memberId(), fixture.checkout());
        StringBuilder canonical = new StringBuilder();
        for (String value : List.of(fixture.checkout().getAddressId(), "0", "2598", "", fixture.skuId(), "2", "CART")) {
            canonical.append(value.length()).append(':').append(value);
        }
        String oldFingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        assertThat(jdbcTemplate.queryForObject("SELECT request_fingerprint FROM shiwu_order_info WHERE id=?", String.class, orderId)).isEqualTo(oldFingerprint);
        assertThat(orderService.create(fixture.memberId(), fixture.checkout())).isEqualTo(orderId);
        assertThat(orderService.detail(fixture.memberId(), orderId).getDiscountAmount()).isZero();
        assertThat(orderService.detail(fixture.memberId(), orderId).getCouponName()).isEmpty();
    }

    /**
     * 模板参数和总量上界由服务层再次检查，不允许非法金额规则
     */
    @Test
    void templateRulesRejectInvalidAmountsCapacityAndRange() {
        CouponSaveRequest input = templateInput(1);
        input.setDiscountAmount(1000L);
        assertCode(() -> couponService.save(input, "test-admin"), CouponErrorCode.INVALID_REQUEST);
        input.setDiscountAmount(200L);
        input.setTotalCount(1000001);
        assertCode(() -> couponService.save(input, "test-admin"), CouponErrorCode.INVALID_REQUEST);
        input.setTotalCount(1);
        input.setEndTime(input.getStartTime());
        assertCode(() -> couponService.save(input, "test-admin"), CouponErrorCode.INVALID_REQUEST);
        input.setEndTime(input.getStartTime().plusHours(1));
        input.setThresholdAmount(9007199254740992L);
        assertCode(() -> couponService.save(input, "test-admin"), CouponErrorCode.INVALID_REQUEST);
    }

    /**
     * 读写和发放权限分别拒绝，初始化超级管理员拥有三项权限与营销菜单
     */
    @Test
    void permissionsAndInitializationFollowContract() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        SessionPrincipal principal = new SessionPrincipal();
        principal.setId("test-admin");
        authenticate("order:read");
        assertThatThrownBy(() -> adminCouponController.page(new CouponQueryRequest(), request)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminCouponController.save(templateInput(1), principal, request)).isInstanceOf(AccessDeniedException.class);
        authenticate("coupon:read");
        assertThat(adminCouponController.page(new CouponQueryRequest(), request).getData()).isNotNull();
        assertThatThrownBy(() -> adminCouponController.grant(grant(member(), template(1)), principal, request)).isInstanceOf(AccessDeniedException.class);
        authenticate("coupon:write");
        String templateId = adminCouponController.save(templateInput(1), principal, request).getData();
        authenticate("coupon:grant");
        assertThat(adminCouponController.grant(grant(member(), templateId), principal, request).getData()).isNotBlank();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_menu WHERE route_name='coupons' AND parent_id=10006", Long.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role_permission rp JOIN shiwu_admin_role r ON r.id=rp.role_id JOIN shiwu_admin_permission p ON p.id=rp.permission_id WHERE r.code='SUPER_ADMIN' AND p.code IN ('coupon:read','coupon:write','coupon:grant')", Long.class)).isEqualTo(3);
    }

    private void authenticate(String... permissions) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test-admin", "unused", Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }

    private String template(int count) {
        return couponService.save(templateInput(count), "test-admin");
    }

    private CouponSaveRequest templateInput(int count) {
        CouponSaveRequest input = new CouponSaveRequest();
        input.setName("满十分减两分");
        input.setThresholdAmount(1000L);
        input.setDiscountAmount(200L);
        input.setTotalCount(count);
        input.setStartTime(LocalDateTime.now(ZoneOffset.UTC).minusHours(1));
        input.setEndTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(1));
        return input;
    }

    private CouponGrantRequest grant(String memberId, String templateId) {
        CouponGrantRequest input = new CouponGrantRequest();
        input.setMemberId(memberId);
        input.setTemplateId(templateId);
        return input;
    }

    private void status(String templateId, int status) {
        CouponStatusRequest input = new CouponStatusRequest();
        input.setId(templateId);
        input.setStatus(status);
        couponService.changeStatus(input, "test-admin");
    }

    private int issued(String templateId) {
        return jdbcTemplate.queryForObject("SELECT issued_count FROM shiwu_coupon_template WHERE id=?", Integer.class, templateId);
    }

    private String couponState(String couponId) {
        return jdbcTemplate.queryForObject("SELECT status FROM shiwu_coupon_member WHERE id=?", String.class, couponId);
    }

    private MockPaymentRequest payment(String orderId) {
        MockPaymentRequest input = new MockPaymentRequest();
        input.setOrderId(orderId);
        input.setSuccess(true);
        return input;
    }

    private Fixture fixture() {
        String memberId = member();
        String categoryId = id();
        String productId = id();
        String skuId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category (id,name,status) VALUES (?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item (id,category_id,name,status) VALUES (?,?,?,'ON_SALE')", productId, categoryId, "优惠券测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku (id,product_id,price,stock) VALUES (?,?,1299,9)", skuId, productId);
        MemberAddressSaveRequest address = new MemberAddressSaveRequest();
        address.setIsDefault(false);
        address.setRecipient("测试收货人");
        address.setPhone("13800138000");
        address.setProvince("广东省");
        address.setCity("深圳市");
        address.setDistrict("南山区");
        address.setDetailAddress("测试路1号");
        String addressId = memberAddressService.save(memberId, address);
        return new Fixture(memberId, skuId, checkout(memberId, skuId, addressId));
    }

    private OrderCheckoutRequest checkout(String memberId, String skuId, String addressId) {
        OrderCheckoutRequest input = new OrderCheckoutRequest();
        input.setAddressId(addressId);
        input.setAddressVersion(0);
        OrderItemRequest item = new OrderItemRequest();
        item.setSkuId(skuId);
        item.setQuantity(2);
        input.setItems(List.of(item));
        input.setExpectedAmount(2598L);
        input.setRequestKey(UUID.randomUUID().toString());
        return input;
    }

    private String member() {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user (id,username) VALUES (?,?)", id, "coupon_" + id);
        return id;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private List<Integer> race(Runnable first, Runnable second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> after(start, first));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> after(start, second));
        start.countDown();
        return List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS));
    }

    private int after(CountDownLatch start, Runnable action) {
        try {
            start.await();
            action.run();
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void assertCode(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    private record Fixture(String memberId, String skuId, OrderCheckoutRequest checkout) {
    }
}
