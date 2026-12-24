package com.shiwu.mall.payment;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import tools.jackson.databind.ObjectMapper;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.service.MemberAddressService;
import com.shiwu.mall.order.dto.request.OrderCheckoutRequest;
import com.shiwu.mall.order.dto.request.OrderItemRequest;
import com.shiwu.mall.order.dto.request.OrderShipRequest;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.order.service.OrderCloseJob;
import com.shiwu.mall.order.service.OrderLifecycleService;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.payment.dto.request.MockPaymentRequest;
import com.shiwu.mall.payment.dto.vo.PaymentVO;
import com.shiwu.mall.payment.exception.PaymentErrorCode;
import com.shiwu.mall.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正式 Mapper 与 H2 事务验证支付、关单和履约的不变量
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.payment.mock-enabled=true",
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/payment_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class PaymentLifecycleIntegrationTests {

    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderLifecycleService orderLifecycleService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private MemberAddressService memberAddressService;
    @Autowired
    private ObjectMapper objectMapper;
    /**
     * 测试夹具写入独立会员商品和历史异常记录
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 失败保留预占，重试成功，成功后的失败请求也只返回成功且不增加记录
     */
    @Test
    void failureThenSuccessAndLateFailureReplayKeepOneConfirmation() {
        Fixture fixture = fixture();
        assertThat(paymentService.config().isMockEnabled()).isTrue();
        assertThat(paymentService.result(fixture.memberId(), fixture.orderId())).isNull();
        assertThat(pay(fixture, false).getStatus()).isEqualTo("FAILED");
        assertStock(fixture, 7, 2);
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("PENDING_PAYMENT");
        PaymentVO paymentVO = pay(fixture, true);
        assertThat(paymentVO.getAmount()).isEqualTo(2598L);
        assertThat(paymentVO.getStatusDesc()).isEqualTo("支付成功");
        assertThat(pay(fixture, false).getId()).isEqualTo(paymentVO.getId());
        assertThat(pay(fixture, true).getId()).isEqualTo(paymentVO.getId());
        assertThat(paymentService.result(fixture.memberId(), fixture.orderId()).getId()).isEqualTo(paymentVO.getId());
        assertStock(fixture, 7, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_payment_record WHERE order_id=?", fixture.orderId())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='CONFIRM'", fixture.orderId())).isEqualTo(1);
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getPaidTime()).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT update_by FROM shiwu_order_info WHERE id=?", String.class, fixture.orderId())).isEqualTo(fixture.memberId());
    }

    /**
     * 不接受客户端金额作为付款依据，未指定结果在服务层同样拒绝
     */
    @Test
    void amountAlwaysComesFromOrderAndSuccessMustBeExplicit() throws Exception {
        Fixture fixture = fixture();
        MockPaymentRequest request = objectMapper.readValue("{\"orderId\":\"" + fixture.orderId() + "\",\"success\":true,\"amount\":1}", MockPaymentRequest.class);
        assertThat(paymentService.mock(fixture.memberId(), request).getAmount()).isEqualTo(2598L);
        request.setSuccess(null);
        assertCode(() -> paymentService.mock(fixture.memberId(), request), PaymentErrorCode.INVALID_REQUEST);
    }

    /**
     * 其他会员不能读取支付结果、支付或确认收货
     */
    @Test
    void ownershipAppliesBeforeIdempotentReplay() {
        Fixture fixture = fixture();
        String attacker = member();
        assertCode(() -> paymentService.result(attacker, fixture.orderId()), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> paymentService.mock(attacker, request(fixture.orderId(), true)), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> orderLifecycleService.receive(attacker, fixture.orderId()), OrderErrorCode.ORDER_NOT_FOUND);
        pay(fixture, true);
        orderLifecycleService.ship(ship(fixture.orderId()), "test-admin");
        orderLifecycleService.receive(fixture.memberId(), fixture.orderId());
        assertCode(() -> orderLifecycleService.receive(attacker, fixture.orderId()), OrderErrorCode.ORDER_NOT_FOUND);
    }

    /**
     * 多个实例的重复成功仅一条成功记录与一次库存确认
     */
    @Test
    void concurrentSuccessIsExactlyOnce() throws Exception {
        Fixture fixture = fixture();
        assertThat(race(() -> pay(fixture, true), () -> pay(fixture, true))).containsOnly(0);
        assertStock(fixture, 7, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_payment_record WHERE order_id=? AND status='SUCCESS'", fixture.orderId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='CONFIRM'", fixture.orderId())).isEqualTo(1);
    }

    /**
     * 付款和会员取消共享订单锁，胜方决定库存唯一终态
     */
    @Test
    void paymentAndCancellationHaveExactlyOneWinner() throws Exception {
        Fixture fixture = fixture();
        List<Integer> results = race(() -> pay(fixture, true), () -> orderService.cancel(fixture.memberId(), fixture.orderId()));
        assertThat(results).contains(0);
        assertThat(results.stream().filter(code -> code == 0).count()).isEqualTo(1);
        assertThat(results).allMatch(code -> code == 0 || code == OrderErrorCode.STATE_CONFLICT.getCode() || code == PaymentErrorCode.STATE_CONFLICT.getCode());
        String status = orderService.detail(fixture.memberId(), fixture.orderId()).getStatus();
        assertStock(fixture, status.equals("CANCELLED") ? 9 : 7, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action IN ('CONFIRM','RELEASE')", fixture.orderId())).isEqualTo(1);
    }

    /**
     * 到期付款不确认库存，关单独立事务释放，重复关单与终态支付拒绝稳定
     */
    @Test
    void expiredPaymentAndConcurrentCloseNeverConfirmStock() throws Exception {
        Fixture fixture = fixture();
        jdbcTemplate.update("UPDATE shiwu_order_info SET expires_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), fixture.orderId());
        assertCode(() -> pay(fixture, true), PaymentErrorCode.ORDER_EXPIRED);
        assertStock(fixture, 7, 2);
        assertThat(race(() -> orderLifecycleService.closeExpired(fixture.orderId()), () -> orderLifecycleService.closeExpired(fixture.orderId()))).containsOnly(0);
        assertThat(orderLifecycleService.closeExpired(fixture.orderId())).isFalse();
        assertCode(() -> pay(fixture, true), PaymentErrorCode.STATE_CONFLICT);
        assertStock(fixture, 9, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_payment_record WHERE order_id=?", fixture.orderId())).isZero();
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_operation WHERE order_id=? AND action='CLOSE'", fixture.orderId())).isEqualTo(1);
    }

    /**
     * 同时发起超时关单与支付，到期支付无论先后都不能成功
     */
    @Test
    void timeoutAndPaymentRaceHasOnlyClosedOutcome() throws Exception {
        Fixture fixture = fixture();
        assertThat(orderLifecycleService.closeExpired(fixture.orderId())).isFalse();
        jdbcTemplate.update("UPDATE shiwu_order_info SET expires_time=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), fixture.orderId());
        List<Integer> results = race(() -> pay(fixture, true), () -> orderLifecycleService.closeExpired(fixture.orderId()));
        assertThat(results).contains(0).allMatch(code -> code == 0 || code == PaymentErrorCode.ORDER_EXPIRED.getCode() || code == PaymentErrorCode.STATE_CONFLICT.getCode());
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("CLOSED");
        assertStock(fixture, 9, 0);
    }

    /**
     * 破损订单失败回滚自身并继续扫描下一单
     */
    @Test
    void badExpiredOrderDoesNotBlockFollowingValidOrder() {
        Fixture bad = fixture();
        Fixture good = fixture();
        jdbcTemplate.update("UPDATE shiwu_order_info SET expires_time=? WHERE id IN (?,?)", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), bad.orderId(), good.orderId());
        jdbcTemplate.update("DELETE FROM shiwu_inventory_reservation WHERE order_id=?", bad.orderId());
        new OrderCloseJob(orderMapper, orderLifecycleService).scan();
        assertThat(orderService.detail(bad.memberId(), bad.orderId()).getStatus()).isEqualTo("PENDING_PAYMENT");
        assertThat(orderService.detail(good.memberId(), good.orderId()).getStatus()).isEqualTo("CLOSED");
        assertStock(good, 9, 0);
    }

    /**
     * 只有付款订单可发货，物流完全相同才幂等，收货只记一次且完成后支付仍重放成功
     */
    @Test
    void shippingAndReceivingAreIdempotentAndRejectInvalidStates() {
        Fixture fixture = fixture();
        OrderShipRequest shipRequest = ship(fixture.orderId());
        assertCode(() -> orderLifecycleService.ship(shipRequest, "test-admin"), OrderErrorCode.STATE_CONFLICT);
        assertCode(() -> orderLifecycleService.receive(fixture.memberId(), fixture.orderId()), OrderErrorCode.STATE_CONFLICT);
        PaymentVO paymentVO = pay(fixture, true);
        assertCode(() -> orderLifecycleService.receive(fixture.memberId(), fixture.orderId()), OrderErrorCode.STATE_CONFLICT);
        orderLifecycleService.ship(shipRequest, "test-admin");
        orderLifecycleService.ship(shipRequest, "test-admin");
        shipRequest.setTrackingNo("不同单号");
        assertCode(() -> orderLifecycleService.ship(shipRequest, "test-admin"), OrderErrorCode.LOGISTICS_CONFLICT);
        orderLifecycleService.receive(fixture.memberId(), fixture.orderId());
        orderLifecycleService.receive(fixture.memberId(), fixture.orderId());
        orderLifecycleService.ship(ship(fixture.orderId()), "test-admin");
        assertThat(pay(fixture, false).getId()).isEqualTo(paymentVO.getId());
        var detail = orderService.detail(fixture.memberId(), fixture.orderId());
        assertThat(detail.getStatus()).isEqualTo("COMPLETED");
        assertThat(detail.getShippedTime()).isNotNull();
        assertThat(detail.getReceivedTime()).isNotNull();
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_operation WHERE order_id=? AND action='SHIP'", fixture.orderId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_operation WHERE order_id=? AND action='RECEIVE'", fixture.orderId())).isEqualTo(1);
        shipRequest.setCarrier(" ");
        assertCode(() -> orderLifecycleService.ship(shipRequest, "test-admin"), OrderErrorCode.LOGISTICS_INVALID);
    }

    private Fixture fixture() {
        String memberId = member();
        String categoryId = id();
        String productId = id();
        String skuId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category (id,name,status) VALUES (?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item (id,category_id,name,status) VALUES (?,?,?,'ON_SALE')", productId, categoryId, "履约测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku (id,product_id,price,stock) VALUES (?,?,1299,9)", skuId, productId);
        MemberAddressSaveRequest address = new MemberAddressSaveRequest();
        address.setIsDefault(false);
        address.setRecipient("测试收货人");
        address.setPhone("13800138000");
        address.setProvince("广东省");
        address.setCity("深圳市");
        address.setDistrict("南山区");
        address.setDetailAddress("测试路1号");
        OrderCheckoutRequest checkout = new OrderCheckoutRequest();
        checkout.setAddressId(memberAddressService.save(memberId, address));
        checkout.setAddressVersion(0);
        OrderItemRequest item = new OrderItemRequest();
        item.setSkuId(skuId);
        item.setQuantity(2);
        checkout.setItems(List.of(item));
        checkout.setExpectedAmount(2598L);
        checkout.setRequestKey(UUID.randomUUID().toString());
        return new Fixture(memberId, skuId, orderService.create(memberId, checkout));
    }

    private String member() {
        String memberId = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user (id,username) VALUES (?,?)", memberId, "payment_" + memberId);
        return memberId;
    }

    private PaymentVO pay(Fixture fixture, boolean success) {
        return paymentService.mock(fixture.memberId(), request(fixture.orderId(), success));
    }

    private MockPaymentRequest request(String orderId, boolean success) {
        MockPaymentRequest input = new MockPaymentRequest();
        input.setOrderId(orderId);
        input.setSuccess(success);
        return input;
    }

    private OrderShipRequest ship(String orderId) {
        OrderShipRequest input = new OrderShipRequest();
        input.setId(orderId);
        input.setCarrier("测试快递");
        input.setTrackingNo("TRACK123");
        return input;
    }

    private void assertStock(Fixture fixture, int stock, int reserved) {
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(stock);
        assertThat(jdbcTemplate.queryForObject("SELECT reserved_stock FROM shiwu_product_sku WHERE id=?", Integer.class, fixture.skuId())).isEqualTo(reserved);
    }

    private long count(String sql, String orderId) {
        return jdbcTemplate.queryForObject(sql, Long.class, orderId);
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

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private record Fixture(String memberId, String skuId, String orderId) {
    }
}
