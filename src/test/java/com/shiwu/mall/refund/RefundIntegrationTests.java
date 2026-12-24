package com.shiwu.mall.refund;

import java.util.List;
import java.util.UUID;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.service.MemberAddressService;
import com.shiwu.mall.order.dto.request.*;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.service.OrderLifecycleService;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.payment.dto.request.MockPaymentRequest;
import com.shiwu.mall.payment.dto.vo.PaymentVO;
import com.shiwu.mall.payment.service.PaymentService;
import com.shiwu.mall.inventory.exception.InventoryErrorCode;
import com.shiwu.mall.product.service.ProductService;
import com.shiwu.mall.product.dto.request.ResourceDeleteRequest;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.refund.dto.request.*;
import com.shiwu.mall.refund.dto.vo.*;
import com.shiwu.mall.refund.controller.admin.AdminRefundController;
import com.shiwu.mall.refund.exception.RefundErrorCode;
import com.shiwu.mall.refund.service.RefundService;
import com.shiwu.mall.report.service.ReportService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.ConfigurableEnvironment;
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
 * 使用正式 Mapper 与事务验证退款归属、状态、库存回补、竞争与失败回滚
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.payment.mock-enabled=true",
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/payment_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/trade_init.sql,classpath:db/refund_init.sql"
})
class RefundIntegrationTests {

    @Autowired
    private RefundService refundService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderLifecycleService orderLifecycleService;
    @Autowired
    private MemberAddressService memberAddressService;
    @Autowired
    private ProductService productService;
    @Autowired
    private ReportService reportService;
    @Autowired
    private AdminRefundController adminRefundController;
    @Autowired
    private ConfigurableEnvironment environment;
    /**
     * 测试夹具通过 SQL 构造独立订单与历史异常数据
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 清除测试线程认证，防止影响其他测试
     */
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 无售后也校验订单归属，未支付、已发货及取消订单均不可申请
     */
    @Test
    void ownershipAndOrderStateAreValidatedBeforeReplay() {
        Fixture fixture = fixture();
        String attacker = member();
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId())).isNull();
        assertCode(() -> refundService.byOrder(attacker, fixture.orderId()), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> refundService.apply(attacker, apply(fixture)), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> refundService.apply(fixture.memberId(), apply(fixture)), RefundErrorCode.STATE_CONFLICT);
        pay(fixture, true);
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertCode(() -> refundService.apply(attacker, apply(fixture)), OrderErrorCode.ORDER_NOT_FOUND);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getId()).isEqualTo(refundId);
        Fixture shipped = fixture();
        pay(shipped, true);
        orderLifecycleService.ship(ship(shipped.orderId()), "test-admin");
        assertCode(() -> refundService.apply(shipped.memberId(), apply(shipped)), RefundErrorCode.STATE_CONFLICT);
        Fixture cancelled = fixture();
        orderService.cancel(cancelled.memberId(), cancelled.orderId());
        assertCode(() -> refundService.apply(cancelled.memberId(), apply(cancelled)), RefundErrorCode.STATE_CONFLICT);
    }

    /**
     * 同原因幂等，不同原因冲突，拒绝后复用售后ID并完整保留操作历史
     */
    @Test
    void rejectedRefundCanReapplyAndKeepHistory() {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertThat(refundService.apply(fixture.memberId(), apply(fixture))).isEqualTo(refundId);
        RefundApplyRequest changed = apply(fixture);
        changed.setReason("不同原因");
        assertCode(() -> refundService.apply(fixture.memberId(), changed), RefundErrorCode.REQUEST_CONFLICT);
        refundService.review(review(refundId, false), "test-admin");
        refundService.review(review(refundId, false), "test-admin");
        assertStock(fixture, 7, 0);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getOperations()).hasSize(2);
        assertThat(refundService.apply(fixture.memberId(), changed)).isEqualTo(refundId);
        RefundVO refundVO = refundService.byOrder(fixture.memberId(), fixture.orderId());
        assertThat(refundVO.getStatus()).isEqualTo("PENDING");
        assertThat(refundVO.getVersion()).isEqualTo(1);
        assertThat(refundVO.getReviewReason()).isEmpty();
        assertThat(refundVO.getReviewTime()).isNull();
        assertThat(refundVO.getOperations()).extracting(RefundOperationVO::getAction).containsExactly("APPLY", "REJECTED", "REAPPLY");
        assertThat(refundVO.getOperations()).extracting(RefundOperationVO::getDescription).containsExactly("会员申请退款：暂时不需要了", "后台拒绝退款：请补充说明", "会员重新申请退款：不同原因");
        assertCode(() -> refundService.review(review(refundId, false), "test-admin"), RefundErrorCode.REVIEW_CONFLICT);
        assertCode(() -> refundService.review(review(refundId, true), "test-admin"), RefundErrorCode.REVIEW_CONFLICT);
        refundService.review(review(refundId, true, 1), "test-admin");
        refundService.review(review(refundId, true, 1), "test-admin");
        assertCode(() -> refundService.review(review(refundId, true), "test-admin"), RefundErrorCode.REVIEW_CONFLICT);
        assertStock(fixture, 9, 0);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getOperations()).hasSize(4);
    }

    /**
     * 并发通过只回补一次，审核说明或结果不同均冲突，已退款申请同原因可重放
     */
    @Test
    void concurrentApprovalReturnsConfirmedStockExactlyOnce() throws Exception {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertThat(race(() -> refundService.review(review(refundId, true), "test-admin"),
                () -> refundService.review(review(refundId, true), "test-admin"))).containsOnly(0);
        assertStock(fixture, 9, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='REFUND'", fixture.orderId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_inventory_reservation WHERE order_id=?", String.class, fixture.orderId())).isEqualTo("REFUNDED");
        assertThat(refundService.apply(fixture.memberId(), apply(fixture))).isEqualTo(refundId);
        assertCode(() -> refundService.review(review(refundId, false), "test-admin"), RefundErrorCode.REVIEW_CONFLICT);
        RefundReviewRequest changed = review(refundId, true);
        changed.setReviewReason("不同审核说明");
        assertCode(() -> refundService.review(changed, "test-admin"), RefundErrorCode.REVIEW_CONFLICT);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getAmount()).isEqualTo(2598L);
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getRefundStatus()).isEqualTo("REFUNDED");
        assertCode(() -> orderLifecycleService.ship(ship(fixture.orderId()), "test-admin"), RefundErrorCode.SHIPMENT_BLOCKED);
    }

    /**
     * 申请与发货竞争使用同一订单锁，只有一个请求可以成功
     */
    @Test
    void shippingAndApplyHaveExactlyOneWinner() throws Exception {
        Fixture fixture = paidFixture();
        List<Integer> results = race(() -> refundService.apply(fixture.memberId(), apply(fixture)),
                () -> orderLifecycleService.ship(ship(fixture.orderId()), "test-admin"));
        assertThat(results.stream().filter(code -> code == 0).count()).isEqualTo(1);
        assertThat(results).allMatch(code -> code == 0 || code == RefundErrorCode.STATE_CONFLICT.getCode()
                || code == RefundErrorCode.SHIPMENT_BLOCKED.getCode());
        RefundVO refundVO = refundService.byOrder(fixture.memberId(), fixture.orderId());
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo(refundVO == null ? "SHIPPED" : "PENDING_SHIPMENT");
        assertStock(fixture, 7, 0);
    }

    /**
     * 审核中阻止发货，拒绝后可以继续正常发货
     */
    @Test
    void rejectionUnblocksShipping() {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertCode(() -> orderLifecycleService.ship(ship(fixture.orderId()), "test-admin"), RefundErrorCode.SHIPMENT_BLOCKED);
        refundService.review(review(refundId, false), "test-admin");
        orderLifecycleService.ship(ship(fixture.orderId()), "test-admin");
        assertThat(orderService.detail(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("SHIPPED");
    }

    /**
     * 第二个规格溢出时首个规格回补、流水、售后与订单操作全部回滚
     */
    @Test
    void overflowRollsBackAllStockAndRefundState() {
        Fixture fixture = paidFixture();
        String extraProduct = id();
        String extraSku = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_item (id,name,status) VALUES (?,?,'OFF_SALE')", extraProduct, "退款边界商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku (id,product_id,price,stock,reserved_stock) VALUES (?,?,1,2147483646,1)", extraSku, extraProduct);
        jdbcTemplate.update("INSERT INTO shiwu_inventory_reservation (id,order_id,product_id,sku_id,quantity,status) VALUES (?,?,?,?,2,'CONFIRMED')", id(), fixture.orderId(), extraProduct, extraSku);
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertCode(() -> refundService.review(review(refundId, true), "test-admin"), InventoryErrorCode.STOCK_LIMIT);
        assertStock(fixture, 7, 0);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("PENDING");
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_reservation WHERE order_id=? AND status='CONFIRMED'", fixture.orderId())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='REFUND'", fixture.orderId())).isZero();
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_operation WHERE order_id=? AND action='REFUND_SUCCESS'", fixture.orderId())).isZero();
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getOperations()).hasSize(1);
    }

    /**
     * 历史已硬删商品明确拒绝退款，不能返回虚假的资金或库存成功
     */
    @Test
    void historicallyDeletedSkuFailsWithoutRefundSuccess() {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        jdbcTemplate.update("DELETE FROM shiwu_product_sku WHERE id=?", fixture.skuId());
        assertCode(() -> refundService.review(review(refundId, true), "test-admin"), InventoryErrorCode.SKU_NOT_FOUND);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("PENDING");
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='REFUND'", fixture.orderId())).isZero();
    }

    /**
     * 未发货已付款商品不得硬删，发货后保持既有删除语义
     */
    @Test
    void productDeletionPreservesRefundableSkuAndAllowsShippedHistory() {
        Fixture fixture = paidFixture();
        String productId = jdbcTemplate.queryForObject("SELECT product_id FROM shiwu_product_sku WHERE id=?", String.class, fixture.skuId());
        jdbcTemplate.update("UPDATE shiwu_product_item SET status='OFF_SALE' WHERE id=?", productId);
        ResourceDeleteRequest input = new ResourceDeleteRequest();
        input.setId(productId);
        input.setVersion(0);
        assertCode(() -> productService.delete(input, "test-admin"), ProductErrorCode.REFUNDABLE_ORDER_EXISTS);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_product_sku WHERE id=?", Long.class, fixture.skuId())).isEqualTo(1);
        orderLifecycleService.ship(ship(fixture.orderId()), "test-admin");
        productService.delete(input, "test-admin");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_product_sku WHERE id=?", Long.class, fixture.skuId())).isZero();
    }

    /**
     * 即使开关为真，生产环境仍拒绝通过退款，拒绝审核不受模拟开关限制
     */
    @Test
    void productionRefusesMockApprovalButAllowsRejection() {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        String[] profiles = environment.getActiveProfiles();
        try {
            environment.setActiveProfiles("test", "prod");
            assertCode(() -> refundService.review(review(refundId, true), "test-admin"), RefundErrorCode.MOCK_DISABLED);
            assertStock(fixture, 7, 0);
            assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("PENDING");
            refundService.review(review(refundId, false), "test-admin");
            assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("REJECTED");
        } finally {
            environment.setActiveProfiles(profiles);
        }
    }

    /**
     * 看板保留历史收入，退款后扣减净额，待审核和已退款均不计可发货任务
     */
    @Test
    void dashboardCountsRefundOnceWithoutChangingHistoricalRevenue() {
        Fixture fixture = paidFixture();
        var baseline = reportService.dashboard(7);
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        assertThat(reportService.dashboard(7).getPendingShipmentCount()).isEqualTo(baseline.getPendingShipmentCount() - 1);
        refundService.review(review(refundId, true), "test-admin");
        refundService.review(review(refundId, true), "test-admin");
        var dashboardVO = reportService.dashboard(7);
        assertThat(dashboardVO.getPaidAmount()).isEqualTo(baseline.getPaidAmount());
        assertThat(dashboardVO.getRefundAmount()).isEqualTo(baseline.getRefundAmount() + 2598);
        assertThat(dashboardVO.getNetPaidAmount()).isEqualTo(baseline.getNetPaidAmount() - 2598);
        assertThat(dashboardVO.getPendingShipmentCount()).isEqualTo(baseline.getPendingShipmentCount() - 1);
    }

    /**
     * 读权限和审核权限独立，分页过滤、枚举和超级管理员初始化授权正确
     */
    @Test
    void permissionsAndPaginationFollowContract() {
        Fixture fixture = paidFixture();
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        SessionPrincipal principal = new SessionPrincipal();
        principal.setId("test-admin");
        authenticate("order:read");
        assertThatThrownBy(() -> adminRefundController.page(new RefundQueryRequest(), servletRequest)).isInstanceOf(AccessDeniedException.class);
        authenticate("refund:read");
        assertThat(adminRefundController.options(servletRequest).getData()).extracting(RefundOptionVO::getCode).containsExactly("PENDING", "REJECTED", "REFUNDED");
        assertThatThrownBy(() -> adminRefundController.review(review(refundId, false), principal, servletRequest)).isInstanceOf(AccessDeniedException.class);
        RefundQueryRequest query = new RefundQueryRequest();
        query.setOrderNo("SW" + fixture.orderId());
        query.setStatus("PENDING");
        assertThat(adminRefundController.page(query, servletRequest).getData().getRecords()).singleElement().satisfies(item -> {
            assertThat(item.getId()).isEqualTo(refundId);
            assertThat(item.getStatusDesc()).isEqualTo("待审核");
            assertThat(item.getCreateTime()).isNotNull();
            assertThat(item.getOperations()).hasSize(1);
        });
        authenticate("refund:review");
        assertThat(adminRefundController.review(review(refundId, false), principal, servletRequest).getData()).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_menu WHERE route_name='refunds' AND parent_id=10004", Long.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role_permission rp JOIN shiwu_admin_role r ON r.id=rp.role_id JOIN shiwu_admin_permission p ON p.id=rp.permission_id WHERE r.code='SUPER_ADMIN' AND p.code IN ('refund:read','refund:review')", Long.class)).isEqualTo(2);
    }

    /**
     * 相同申请跨实例并发只创建一条售后及一条申请记录
     */
    @Test
    void concurrentApplyIsExactlyOnce() throws Exception {
        Fixture fixture = paidFixture();
        assertThat(race(() -> refundService.apply(fixture.memberId(), apply(fixture)),
                () -> refundService.apply(fixture.memberId(), apply(fixture)))).containsOnly(0);
        RefundVO refundVO = refundService.byOrder(fixture.memberId(), fixture.orderId());
        assertThat(refundVO.getVersion()).isZero();
        assertThat(refundVO.getOperations()).hasSize(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_refund_info WHERE order_id=?", fixture.orderId())).isEqualTo(1);
    }

    /**
     * 服务层拒绝缺失轮次、负轮次及空白原因，防止绕过控制器校验
     */
    @Test
    void serviceRejectsMissingCycleAndInvalidReason() {
        Fixture fixture = paidFixture();
        RefundApplyRequest invalidApply = apply(fixture);
        invalidApply.setReason("   ");
        assertCode(() -> refundService.apply(fixture.memberId(), invalidApply), RefundErrorCode.INVALID_REQUEST);
        String refundId = refundService.apply(fixture.memberId(), apply(fixture));
        RefundReviewRequest invalidReview = review(refundId, true);
        invalidReview.setVersion(null);
        assertCode(() -> refundService.review(invalidReview, "test-admin"), RefundErrorCode.INVALID_REQUEST);
        invalidReview.setVersion(-1);
        assertCode(() -> refundService.review(invalidReview, "test-admin"), RefundErrorCode.INVALID_REQUEST);
        assertThat(refundService.byOrder(fixture.memberId(), fixture.orderId()).getStatus()).isEqualTo("PENDING");
        assertStock(fixture, 7, 0);
    }

    private void authenticate(String... permissions) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test-admin", "unused",
                Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }

    private Fixture paidFixture() {
        Fixture fixture = fixture();
        pay(fixture, true);
        return fixture;
    }

    private RefundApplyRequest apply(Fixture fixture) {
        RefundApplyRequest input = new RefundApplyRequest();
        input.setOrderId(fixture.orderId());
        input.setReason("暂时不需要了");
        return input;
    }

    private RefundReviewRequest review(String id, boolean approved) {
        return review(id, approved, 0);
    }

    private RefundReviewRequest review(String id, boolean approved, int version) {
        RefundReviewRequest input = new RefundReviewRequest();
        input.setId(id);
        input.setApproved(approved);
        input.setVersion(version);
        input.setReviewReason(approved ? "同意整单退款" : "请补充说明");
        return input;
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
