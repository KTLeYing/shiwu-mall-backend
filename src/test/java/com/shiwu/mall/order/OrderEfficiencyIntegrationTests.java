package com.shiwu.mall.order;

import java.time.LocalDateTime;
import java.sql.Connection;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.exception.CartErrorCode;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.order.controller.admin.AdminOrderController;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.request.OrderRebuyRequest;
import com.shiwu.mall.order.dto.vo.OrderExportVO;
import com.shiwu.mall.order.dto.vo.OrderRebuyItemVO;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.order.service.OrderExportService;
import com.shiwu.mall.order.service.OrderRebuyService;
import com.shiwu.mall.order.util.OrderCsvWriter;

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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

/**
 * 正式 SQL 和数据库事务验证复购幂等、部分失败与安全订单导出
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
@Sql(scripts = "/db/order_rebuy_schema.sql", config = @SqlConfig(encoding = "UTF-8"))
class OrderEfficiencyIntegrationTests {

    @Autowired
    private OrderRebuyService orderRebuyService;
    @Autowired
    private OrderExportService orderExportService;
    @Autowired
    private CartService cartService;
    @Autowired
    private AdminOrderController adminOrderController;
    @Autowired
    private TransactionTemplate transactionTemplate;
    /**
     * 仅构造相互隔离的订单和商品测试夹具
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoSpyBean
    private OrderMapper orderMapper;
    @MockitoSpyBean
    private CartService cartServiceSpy;

    /**
     * 清除测试方法级权限与行为桩
     */
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        reset(orderMapper, cartServiceSpy);
    }

    /**
     * 同键重试返回首次结果，商品下架与购物车变化不影响重放
     */
    @Test
    void rebuyReplaysOriginalAndRejectsDifferentOrderAndOwner() {
        String memberId = member();
        String skuId = product(20);
        String orderId = order(memberId);
        item(orderId, skuId, 2);
        OrderRebuyRequest input = rebuy(orderId);
        List<OrderRebuyItemVO> first = orderRebuyService.rebuy(memberId, input);
        assertThat(first).singleElement().satisfies(result -> {
            assertThat(result.getSkuId()).isEqualTo(skuId);
            assertThat(result.getQuantity()).isEqualTo(2);
            assertThat(result.getCode()).isZero();
            assertThat(result.getName()).isEqualTo("原订单名称");
        });
        jdbcTemplate.update("UPDATE shiwu_product_sku SET status=0 WHERE id=?", skuId);
        assertThat(orderRebuyService.rebuy(memberId, input)).isEqualTo(first);
        assertThat(cartQuantity(memberId, skuId)).isEqualTo(2);
        input.setId(order(memberId));
        assertCode(() -> orderRebuyService.rebuy(memberId, input), 62003);
        assertCode(() -> orderRebuyService.rebuy(member(), rebuy(orderId)), 62001);
        assertCode(() -> orderRebuyService.rebuy(memberId, rebuy(id())), 62001);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_rebuy WHERE member_id=?", Long.class, memberId)).isEqualTo(1);
    }

    /**
     * 库存累计超限、失效规格失败不妨碍其余规格提交
     */
    @Test
    void rebuyCommitsSuccessfulItemsAlongsideBusinessFailures() {
        String memberId = member();
        String stockSku = product(3);
        String validSku = product(8);
        String disabledSku = product(8);
        CartAddRequest add = new CartAddRequest();
        add.setSkuId(stockSku);
        add.setQuantity(2);
        cartService.add(memberId, add);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET status=0 WHERE id=?", disabledSku);
        String orderId = order(memberId);
        item(orderId, stockSku, 2);
        item(orderId, validSku, 3);
        item(orderId, disabledSku, 1);
        List<OrderRebuyItemVO> results = orderRebuyService.rebuy(memberId, rebuy(orderId));
        assertThat(results).extracting(OrderRebuyItemVO::getCode)
                .containsExactly(CartErrorCode.STOCK_INSUFFICIENT.getCode(), 0, CartErrorCode.PRODUCT_UNAVAILABLE.getCode());
        assertThat(cartQuantity(memberId, stockSku)).isEqualTo(2);
        assertThat(cartQuantity(memberId, validSku)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_cart_item WHERE member_id=?", Long.class, memberId)).isEqualTo(2);
    }

    /**
     * 满购物车拒绝新增规格，仍允许合并原有规格数量
     */
    @Test
    void fullCartStillAllowsExistingSkuAfterNewSkuFails() {
        String memberId = member();
        String existingSku = product(20);
        String newSku = product(20);
        jdbcTemplate.update("INSERT INTO shiwu_cart_item(id,member_id,sku_id,quantity,version) VALUES(?,?,?,1,0)", id(), memberId, existingSku);
        jdbcTemplate.batchUpdate("INSERT INTO shiwu_cart_item(id,member_id,sku_id,quantity,version) VALUES(?,?,?,1,0)",
                IntStream.range(0, 99).mapToObj(index -> new Object[]{id(), memberId, id()}).toList());
        String orderId = order(memberId);
        item(orderId, newSku, 1);
        item(orderId, existingSku, 2);
        assertThat(orderRebuyService.rebuy(memberId, rebuy(orderId))).extracting(OrderRebuyItemVO::getCode)
                .containsExactly(CartErrorCode.CART_LIMIT.getCode(), 0);
        assertThat(cartQuantity(memberId, existingSku)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_cart_item WHERE member_id=?", Long.class, memberId)).isEqualTo(100);
    }

    /**
     * 保存点后出现系统异常时成功加购和幂等结果一起回滚
     */
    @Test
    void systemFailureRollsBackAllItemsAndIdempotencyRecord() {
        String memberId = member();
        String firstSku = product(8);
        String failedSku = product(8);
        String orderId = order(memberId);
        item(orderId, firstSku, 1);
        item(orderId, failedSku, 1);
        doAnswer(invocation -> {
            CartAddRequest add = invocation.getArgument(1);
            if (failedSku.equals(add.getSkuId())) {
                throw new IllegalStateException("测试系统失败");
            }
            return invocation.callRealMethod();
        }).when(cartServiceSpy).addForRebuy(eq(memberId), any(CartAddRequest.class));
        assertThatThrownBy(() -> orderRebuyService.rebuy(memberId, rebuy(orderId))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_cart_item WHERE member_id=?", Long.class, memberId)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_rebuy WHERE member_id=?", Long.class, memberId)).isZero();
    }

    /**
     * 同会员同键并发在会员锁后只加购一次
     */
    @Test
    void concurrentRebuyWithSameKeyAddsOnlyOnce() throws Exception {
        String memberId = member();
        String skuId = product(20);
        String orderId = order(memberId);
        item(orderId, skuId, 2);
        OrderRebuyRequest input = rebuy(orderId);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<List<OrderRebuyItemVO>> first = CompletableFuture.supplyAsync(() -> after(start, memberId, input));
        CompletableFuture<List<OrderRebuyItemVO>> second = CompletableFuture.supplyAsync(() -> after(start, memberId, input));
        start.countDown();
        assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo(second.get(20, TimeUnit.SECONDS));
        assertThat(cartQuantity(memberId, skuId)).isEqualTo(2);
    }

    /**
     * 已有事务先读取过结果表，会员锁后仍读取后来提交的结果
     */
    @Test
    void rebuyRechecksResultAfterEarlierTransactionRead() throws Exception {
        String memberId = member();
        String skuId = product(20);
        String orderId = order(memberId);
        item(orderId, skuId, 1);
        OrderRebuyRequest input = rebuy(orderId);
        TransactionTemplate snapshotTransaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
        // H2 的 RR 锁定读仍受旧快照影响，与 MySQL 当前读不同，此处验证 RC 下真实并发重放
        snapshotTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        snapshotTransaction.executeWithoutResult(status -> {
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_rebuy", Long.class);
            CompletableFuture.runAsync(() -> orderRebuyService.rebuy(memberId, input)).join();
            assertThat(orderRebuyService.rebuy(memberId, input)).singleElement().satisfies(result -> assertThat(result.getCode()).isZero());
        });
        assertThat(cartQuantity(memberId, skuId)).isEqualTo(1);
    }

    /**
     * 导出中文状态、元金额和北京时间，忽略分页且不包含隐私字段
     */
    @Test
    void exportUsesSafeProjectionFormattingAndSharedFilters() {
        String memberId = member();
        String orderId = order(memberId);
        jdbcTemplate.update("UPDATE shiwu_order_info SET total_amount=1299,discount_amount=200,shipping_amount=1,pay_amount=1100,"
                + "carrier=?,tracking_no=?,create_time=?,update_time=? WHERE id=?", "=cmd,\"物流\"", "\t@sum(1)",
                LocalDateTime.of(2026, 1, 1, 20, 0), LocalDateTime.of(2026, 1, 2, 0, 30), orderId);
        OrderQueryRequest query = query(memberId);
        query.setPage(0);
        query.setPageSize(100000);
        query.setStatus("COMPLETED");
        query.setStartTime(LocalDateTime.of(2026, 1, 1, 0, 0));
        query.setEndTime(LocalDateTime.of(2026, 1, 3, 0, 0));
        OrderExportVO exportVO = orderExportService.export(query);
        assertThat(exportVO.getFileName()).matches("订单导出_[0-9]{14}\\.csv");
        assertThat(exportVO.getContent()).startsWith("\uFEFF\"订单编号\"")
                .contains("\"已完成\",\"12.99\",\"2.00\",\"0.01\",\"11.00\"")
                .contains("\"'=cmd,\"\"物流\"\"\"", "\"'\t@sum(1)\"", "2026-01-02 04:00:00", "2026-01-02 08:30:00")
                .doesNotContain("隐私收货人", "隐私地址", "13800000000", "会员ID");
        query.setOrderNo("不存在的订单编号");
        assertThat(orderExportService.export(query).getContent().lines().count()).isEqualTo(1);
        query.setStartTime(LocalDateTime.of(2027, 1, 1, 0, 0));
        assertCode(() -> orderExportService.export(query), 62000);
    }

    /**
     * 5000 条允许导出，超过上限业务拒绝而不截断
     */
    @Test
    void exportEnforcesExactLimit() {
        String memberId = member();
        jdbcTemplate.batchUpdate("INSERT INTO shiwu_order_info(id,member_id,order_no,request_key,status) VALUES(?,?,?,?,?)",
                IntStream.range(0, 5000).mapToObj(index -> {
                    String orderId = id();
                    return new Object[]{orderId, memberId, "LIMIT" + orderId, orderId, "COMPLETED"};
                }).toList());
        assertThat(orderExportService.export(query(memberId)).getContent().lines().count()).isEqualTo(5001);
        order(memberId);
        assertCode(() -> orderExportService.export(query(memberId)), 62011);
    }

    /**
     * count 后另事务插入不会污染本次导出的可重复读快照
     */
    @Test
    void exportCountAndRowsUseOneRepeatableReadSnapshot() {
        String memberId = member();
        order(memberId);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                    .isEqualTo(Connection.TRANSACTION_REPEATABLE_READ);
            // MyBatis Mapper 是 JDK 代理，使用同一事务连接执行等价 count 以在两次读取间插入并发写入
            long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", Long.class, memberId);
            CompletableFuture.runAsync(() -> order(memberId)).join();
            return count;
        }).when(orderMapper).count(any(OrderQueryRequest.class), isNull());
        assertThat(orderExportService.export(query(memberId)).getContent().lines().count()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", Long.class, memberId)).isEqualTo(2);
    }

    /**
     * 方法级权限必须同时要求读取和导出权限
     */
    @Test
    void exportRequiresBothPermissions() {
        for (String[] permissions : List.of(new String[]{}, new String[]{"order:read"}, new String[]{"order:export"})) {
            authenticate(permissions);
            assertThatThrownBy(() -> adminOrderController.export(query(member()), new MockHttpServletRequest()))
                    .isInstanceOf(AccessDeniedException.class);
        }
        authenticate("order:read", "order:export");
        assertThat(adminOrderController.export(query(member()), new MockHttpServletRequest()).getCode()).isZero();
    }

    /**
     * 所有公式前缀、控制前缀和引号都以安全文本输出
     */
    @Test
    void csvEscapesFormulasControlPrefixesAndQuotes() {
        for (String prefix : List.of("=", "+", "-", "@", "\t", "\r", "\n", "  =", " \t@")) {
            assertThat(OrderCsvWriter.row(prefix + "文本")).startsWith("\"'");
        }
        assertThat(OrderCsvWriter.row("a\"b,c", null, "普通文本")).isEqualTo("\"a\"\"b,c\",\"\",\"普通文本\"\r\n");
    }

    private void authenticate(String... permissions) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test-admin", "unused",
                Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }

    private List<OrderRebuyItemVO> after(CountDownLatch start, String memberId, OrderRebuyRequest input) {
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("并发测试等待超时");
            }
            return orderRebuyService.rebuy(memberId, input);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private OrderRebuyRequest rebuy(String orderId) {
        OrderRebuyRequest input = new OrderRebuyRequest();
        input.setId(orderId);
        input.setRequestKey(UUID.randomUUID().toString());
        return input;
    }

    private OrderQueryRequest query(String memberId) {
        OrderQueryRequest input = new OrderQueryRequest();
        input.setMemberId(memberId);
        return input;
    }

    private String member() {
        String memberId = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username) VALUES(?,?)", memberId, "eff_" + memberId);
        return memberId;
    }

    private String product(int stock) {
        String categoryId = id();
        String productId = id();
        String skuId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "当前商品名称");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,?)", skuId, productId, stock);
        return skuId;
    }

    private String order(String memberId) {
        String orderId = id();
        jdbcTemplate.update("INSERT INTO shiwu_order_info(id,member_id,order_no,request_key,status,recipient,phone,address_text) "
                + "VALUES(?,?,?,?,'COMPLETED','隐私收货人','13800000000','隐私地址')", orderId, memberId, "EFF" + orderId, orderId);
        return orderId;
    }

    private void item(String orderId, String skuId, int quantity) {
        jdbcTemplate.update("INSERT INTO shiwu_order_item(id,order_id,sku_id,name,quantity) VALUES(?,?,?,'原订单名称',?)",
                id(), orderId, skuId, quantity);
    }

    private int cartQuantity(String memberId, String skuId) {
        return jdbcTemplate.queryForObject("SELECT quantity FROM shiwu_cart_item WHERE member_id=? AND sku_id=?", Integer.class, memberId, skuId);
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private void assertCode(Runnable action, int code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode().getCode()).isEqualTo(code));
    }
}
