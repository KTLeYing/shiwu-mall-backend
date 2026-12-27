package com.shiwu.mall.order;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.inventory.dto.request.InventoryAdjustRequest;
import com.shiwu.mall.inventory.dto.request.InventoryQueryRequest;
import com.shiwu.mall.inventory.exception.InventoryErrorCode;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.service.MemberAddressService;
import com.shiwu.mall.order.dto.request.OrderCheckoutRequest;
import com.shiwu.mall.order.dto.request.OrderItemRequest;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.product.dto.request.ProductSaveRequest;
import com.shiwu.mall.product.dto.request.ProductSkuRequest;
import com.shiwu.mall.product.dto.request.ProductSpecificationRequest;
import com.shiwu.mall.product.dto.request.ResourceDeleteRequest;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.dto.vo.ProductSkuVO;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.service.ProductService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用正式脚本验证跨会员并发、幂等、快照归属与库存事务不变量
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class OrderInventoryIntegrationTests {

    @Autowired
    private OrderService orderService;
    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private CartService cartService;
    @Autowired
    private MemberAddressService memberAddressService;
    @Autowired
    private ProductService productService;
    @Autowired
    private TransactionTemplate transactionTemplate;
    /**
     * 测试夹具直接构造独立账号商品和历史异常数据
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 同一商品两个规格分别加购，实际规格价格结算并持久化规格文字快照
     */
    @Test
    void twoVariantsUseIndependentCartPricesStockAndImmutableOrderSkuSnapshots() {
        ProductVO productVO = multiProduct(5);
        String firstSku = productVO.getSkus().get(0).getId();
        String secondSku = productVO.getSkus().get(1).getId();
        String memberId = member();
        String firstCart = cart(memberId, firstSku, 1);
        String secondCart = cart(memberId, secondSku, 2);
        assertThat(cartService.list(memberId).getItems()).hasSize(2);
        assertThat(cartService.list(memberId).getSelectedAmount()).isEqualTo(6500L);
        OrderCheckoutRequest input = checkout(memberId, secondSku, 2);
        input.setItems(List.of(item(firstSku, 1), item(secondSku, 2)));
        input.setCartItemIds(List.of(firstCart, secondCart));
        input.setExpectedAmount(6500L);
        assertThat(orderService.preview(memberId, input).getItems()).extracting(OrderItemVO::getPrice)
                .containsExactly(1500L, 2500L);
        String orderId = orderService.create(memberId, input);
        assertStock(firstSku, 4, 1);
        assertStock(secondSku, 3, 2);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET name='已改名',price=9999 WHERE id=?", secondSku);
        assertThat(orderService.detail(memberId, orderId).getItems()).extracting(OrderItemVO::getSkuName)
                .containsExactly("红色", "蓝色");
        assertThat(orderService.detail(memberId, orderId).getPayAmount()).isEqualTo(6500L);
        orderService.cancel(memberId, orderId);
        assertStock(firstSku, 5, 0);
        assertStock(secondSku, 5, 0);
    }

    /**
     * 停用规格禁止新交易，历史支付和退款仍只处理原规格库存
     */
    @Test
    void disabledVariantBlocksNewPurchasesWhileConfirmedRefundRestoresOnlyItsStock() {
        ProductVO productVO = multiProduct(5);
        String firstSku = productVO.getSkus().get(0).getId();
        String secondSku = productVO.getSkus().get(1).getId();
        String memberId = member();
        String cartId = cart(memberId, secondSku, 1);
        OrderCheckoutRequest input = checkout(memberId, secondSku, 2);
        input.setExpectedAmount(5000L);
        String orderId = orderService.create(memberId, input);
        transactionTemplate.executeWithoutResult(status -> {
            OrderVO locked = orderService.locked(orderId);
            orderService.transition(locked, OrderStatusEnum.PENDING_PAYMENT, OrderStatusEnum.PENDING_SHIPMENT, memberId);
            inventoryService.confirm(orderId, memberId);
        });
        assertStock(secondSku, 3, 0);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET status=0 WHERE id=?", secondSku);
        assertThat(cartService.list(memberId).getItems().stream().filter(item -> item.getId().equals(cartId)).findFirst().orElseThrow().getSkuName()).isEqualTo("蓝色");
        assertThat(cartService.list(memberId).getItems().get(0).getValid()).isFalse();
        OrderCheckoutRequest blocked = checkout(memberId, secondSku, 1);
        assertCode(() -> orderService.create(memberId, blocked), OrderErrorCode.PRODUCT_UNAVAILABLE);
        inventoryService.refund(orderId, memberId);
        inventoryService.refund(orderId, memberId);
        assertStock(secondSku, 5, 0);
        assertStock(firstSku, 5, 0);
    }

    /**
     * 同商品多规格任一条件预占失败时，全部规格、快照和购物车都回滚
     */
    @Test
    void sameProductMultiVariantReservationFailureRollsBackEverySku() {
        ProductVO productVO = multiProduct(5);
        String firstSku = productVO.getSkus().get(0).getId();
        String secondSku = productVO.getSkus().get(1).getId();
        String memberId = member();
        OrderCheckoutRequest input = checkout(memberId, firstSku, 1);
        input.setItems(List.of(item(firstSku, 1), item(secondSku, 1)));
        input.setExpectedAmount(4000L);
        input.setCartItemIds(List.of(cart(memberId, firstSku, 1), cart(memberId, secondSku, 1)));
        jdbcTemplate.update("UPDATE shiwu_product_sku SET reserved_stock=2147483647 WHERE id=?", secondSku);
        assertCode(() -> orderService.create(memberId, input), InventoryErrorCode.STOCK_INSUFFICIENT);
        assertStock(firstSku, 5, 0);
        assertThat(cartService.list(memberId).getItems()).hasSize(2);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", memberId)).isZero();
    }

    /**
     * 同商品不同规格并发下单互不借用库存，最后一件规格仍只有一位胜出
     */
    @Test
    void variantLastStockCompetitionDoesNotConsumeSiblingStock() throws Exception {
        ProductVO productVO = multiProduct(1);
        String skuId = productVO.getSkus().get(1).getId();
        String firstMember = member();
        String secondMember = member();
        OrderCheckoutRequest first = checkout(firstMember, skuId, 1);
        OrderCheckoutRequest second = checkout(secondMember, skuId, 1);
        first.setExpectedAmount(2500L);
        second.setExpectedAmount(2500L);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.create(firstMember, first)));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.create(secondMember, second)));
        start.countDown();
        assertThat(List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, InventoryErrorCode.STOCK_INSUFFICIENT.getCode());
        assertStock(skuId, 0, 1);
        assertStock(productVO.getSkus().get(0).getId(), 1, 0);
    }

    private ProductVO multiProduct(int stock) {
        String categoryId = newId();
        String imageId = newId();
        jdbcTemplate.update("INSERT INTO shiwu_product_category (id,name,status) VALUES (?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_image (id,content_type,content) VALUES (?,'image/png',?)", imageId, new byte[]{1});
        ProductSaveRequest input = new ProductSaveRequest();
        input.setCategoryId(categoryId);
        input.setName("多规格测试商品");
        input.setDescription("独立规格库存");
        input.setStatus("ON_SALE");
        input.setImageIds(List.of(imageId));
        ProductSpecificationRequest specification = new ProductSpecificationRequest();
        specification.setName("颜色");
        specification.setValues(List.of("红色", "蓝色"));
        input.setSpecifications(List.of(specification));
        ProductSkuRequest first = new ProductSkuRequest();
        first.setSpecValues(List.of("红色"));
        first.setPrice(1500);
        first.setStock(stock);
        ProductSkuRequest second = new ProductSkuRequest();
        second.setSpecValues(List.of("蓝色"));
        second.setPrice(2500);
        second.setStock(stock);
        input.setSkus(List.of(first, second));
        return productService.detail(productService.save(input, "test"), false);
    }

    /**
     * 只剩一件库存时两个会员竞争仅有一人成功
     */
    @Test
    void lastStockCompetitionHasOneWinnerAcrossMembers() throws Exception {
        String skuId = product(1);
        String firstMember = member();
        String secondMember = member();
        OrderCheckoutRequest first = checkout(firstMember, skuId, 1);
        OrderCheckoutRequest second = checkout(secondMember, skuId, 1);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.create(firstMember, first)));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.create(secondMember, second)));
        start.countDown();
        assertThat(List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, InventoryErrorCode.STOCK_INSUFFICIENT.getCode());
        assertStock(skuId, 0, 1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_item WHERE sku_id=?", skuId)).isEqualTo(1);
    }

    /**
     * 同会员相同幂等键并发只创建一单，购物车被消费后仍可原样重放
     */
    @Test
    void duplicateKeyConcurrencyReplaysOriginalBeforeConsumedCartChecks() throws Exception {
        String memberId = member();
        String skuId = product(8);
        OrderCheckoutRequest input = checkout(memberId, skuId, 2);
        input.setCartItemIds(List.of(cart(memberId, skuId, 2)));
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<String> one = CompletableFuture.supplyAsync(() -> createAfter(start, memberId, input));
        CompletableFuture<String> two = CompletableFuture.supplyAsync(() -> createAfter(start, memberId, input));
        start.countDown();
        String id = one.get(20, TimeUnit.SECONDS);
        assertThat(two.get(20, TimeUnit.SECONDS)).isEqualTo(id);
        jdbcTemplate.update("UPDATE shiwu_product_item SET status='OFF_SALE' WHERE id=(SELECT product_id FROM shiwu_product_sku WHERE id=?)", skuId);
        jdbcTemplate.update("DELETE FROM shiwu_member_address WHERE id=?", input.getAddressId());
        assertThat(orderService.create(memberId, input)).isEqualTo(id);
        assertThat(cartService.list(memberId).getItems()).isEmpty();
        assertStock(skuId, 6, 2);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", memberId)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=?", id)).isEqualTo(1);
    }

    /**
     * 复用幂等键修改数量金额备注或购物车标识都明确拒绝
     */
    @Test
    void changedPayloadCannotReuseRequestKey() {
        String memberId = member();
        OrderCheckoutRequest input = checkout(memberId, product(9), 1);
        orderService.create(memberId, input);
        input.setRemark("修改备注");
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.REQUEST_CONFLICT);
        input.setRemark("");
        input.setExpectedAmount(1300L);
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.REQUEST_CONFLICT);
        input.setExpectedAmount(1299L);
        input.getItems().get(0).setQuantity(2);
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.REQUEST_CONFLICT);
        input.getItems().get(0).setQuantity(1);
        input.setCartItemIds(List.of("999999"));
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.REQUEST_CONFLICT);
    }

    /**
     * 第二行条件预占失败时首行预占与订单快照一起回滚且保留购物车
     */
    @Test
    void multiProductReservationFailureRollsBackAllWritesAndCart() {
        String memberId = member();
        String firstSku = product(9);
        String secondSku = product(9);
        OrderCheckoutRequest input = checkout(memberId, firstSku, 1);
        input.setItems(List.of(item(firstSku, 1), item(secondSku, 1)));
        input.setExpectedAmount(2598L);
        input.setCartItemIds(List.of(cart(memberId, firstSku, 1), cart(memberId, secondSku, 1)));
        jdbcTemplate.update("UPDATE shiwu_product_sku SET reserved_stock=2147483647 WHERE id=?", secondSku);
        assertCode(() -> orderService.create(memberId, input), InventoryErrorCode.STOCK_INSUFFICIENT);
        assertStock(firstSku, 9, 0);
        assertThat(cartService.list(memberId).getItems()).hasSize(2);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_info WHERE member_id=?", memberId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_reservation WHERE sku_id=?", firstSku)).isZero();
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE sku_id=?", firstSku)).isZero();
    }

    /**
     * 价格变化要求重新确认，购物车必须逐行对应同一数量
     */
    @Test
    void priceAndCartQuantityAreRevalidatedWithoutReservingOnPreview() {
        String memberId = member();
        String skuId = product(9);
        OrderCheckoutRequest input = checkout(memberId, skuId, 2);
        assertThat(orderService.preview(memberId, input).getPayAmount()).isEqualTo(2598L);
        assertStock(skuId, 9, 0);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET price=1300 WHERE id=?", skuId);
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.PRICE_CHANGED);
        input.setExpectedAmount(2600L);
        input.setCartItemIds(List.of(cart(memberId, skuId, 1)));
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.CART_MISMATCH);
        assertStock(skuId, 9, 0);
    }

    /**
     * 事务已有缺货目录缓存时，补货后的当前库存仍允许已选购物车结算
     */
    @Test
    void staleCatalogReadCannotRejectReplenishedSelectedCart() {
        String memberId = member();
        String skuId = product(2);
        String productId = jdbcTemplate.queryForObject("SELECT product_id FROM shiwu_product_sku WHERE id=?", String.class, skuId);
        OrderCheckoutRequest input = checkout(memberId, skuId, 2);
        input.setCartItemIds(List.of(cart(memberId, skuId, 2)));
        jdbcTemplate.update("UPDATE shiwu_product_sku SET stock=1 WHERE id=?", skuId);
        String id = transactionTemplate.execute(status -> {
            assertThat(productService.detail(productId, true).getStock()).isEqualTo(1);
            CompletableFuture.runAsync(() -> jdbcTemplate.update("UPDATE shiwu_product_sku SET stock=2 WHERE id=?", skuId)).join();
            assertThat(productService.detail(productId, true).getStock()).isEqualTo(1);
            return orderService.create(memberId, input);
        });
        assertThat(orderService.detail(memberId, id).getPayAmount()).isEqualTo(2598L);
        assertStock(skuId, 0, 2);
        assertThat(cartService.list(memberId).getItems()).isEmpty();
    }

    /**
     * 商品地址变化与下架不影响历史快照图片，其他会员不可查询或取消
     */
    @Test
    void snapshotsAndImagesSurviveChangesAndEnforceOwnership() {
        String memberId = member();
        String attacker = member();
        String skuId = product(9);
        String imageId = newId();
        String productId = jdbcTemplate.queryForObject("SELECT product_id FROM shiwu_product_sku WHERE id=?", String.class, skuId);
        jdbcTemplate.update("INSERT INTO shiwu_product_image (id,content_type,content) VALUES (?,'image/png',?)", imageId, new byte[]{1, 2, 3});
        jdbcTemplate.update("INSERT INTO shiwu_product_gallery (id,product_id,image_id,sort_order) VALUES (?,?,?,0)", newId(), productId, imageId);
        OrderCheckoutRequest input = checkout(memberId, skuId, 1);
        String id = orderService.create(memberId, input);
        OrderVO original = orderService.detail(memberId, id);
        String itemId = original.getItems().get(0).getId();
        jdbcTemplate.update("UPDATE shiwu_product_item SET name='新名称',status='OFF_SALE' WHERE id=?", productId);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET price=1999 WHERE id=?", skuId);
        jdbcTemplate.update("UPDATE shiwu_member_address SET recipient='新收货人',detail_address='新地址' WHERE id=?", input.getAddressId());
        OrderVO snapshot = orderService.detail(memberId, id);
        assertThat(snapshot.getRecipient()).isEqualTo("收货人");
        assertThat(snapshot.getAddressText()).contains("测试路1号");
        assertThat(snapshot.getItems().get(0).getName()).isEqualTo("测试商品");
        assertThat(snapshot.getItems().get(0).getPrice()).isEqualTo(1299L);
        assertThat(snapshot.getItems().get(0).getCoverUrl()).isEqualTo("/api/h5/order/image/" + itemId);
        assertThat(orderService.image(memberId, itemId).getContent()).containsExactly(1, 2, 3);
        assertCode(() -> orderService.detail(attacker, id), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> orderService.image(attacker, itemId), OrderErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> orderService.cancel(attacker, id), OrderErrorCode.ORDER_NOT_FOUND);
        assertThat(orderService.page(attacker, new OrderQueryRequest()).getRecords()).isEmpty();
        ResourceDeleteRequest delete = new ResourceDeleteRequest();
        delete.setId(productId);
        delete.setVersion(0);
        assertCode(() -> productService.delete(delete, "test"), ProductErrorCode.INVENTORY_HELD);
        orderService.cancel(memberId, id);
        productService.delete(delete, "test");
        inventoryService.release(id, memberId);
        assertThat(orderService.detail(memberId, id).getItems().get(0).getName()).isEqualTo("测试商品");
        assertThat(orderService.image(memberId, itemId).getContent()).containsExactly(1, 2, 3);
    }

    /**
     * 重复并发取消只释放一次，库存确认与取消使用同一订单行锁
     */
    @Test
    void concurrentCancelAndConfirmCannotBothWinAndHooksAreIdempotent() throws Exception {
        String memberId = member();
        String skuId = product(9);
        String id = orderService.create(memberId, checkout(memberId, skuId, 2));
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.cancel(memberId, id)));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.cancel(memberId, id)));
        start.countDown();
        assertThat(List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS))).containsOnly(0);
        inventoryService.release(id, memberId);
        assertStock(skuId, 9, 0);
        assertThat(orderService.detail(memberId, id).getStatus()).isEqualTo("CANCELLED");
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='RELEASE'", id)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM shiwu_order_operation WHERE order_id=? AND action='CANCEL'", id)).isEqualTo(1);
        String other = orderService.create(memberId, checkout(memberId, skuId, 1));
        transactionTemplate.executeWithoutResult(status -> {
            OrderVO locked = orderService.locked(other);
            orderService.transition(locked, OrderStatusEnum.PENDING_PAYMENT,
                    OrderStatusEnum.PENDING_SHIPMENT, memberId);
            inventoryService.confirm(other, memberId);
            inventoryService.confirm(other, memberId);
        });
        assertCode(() -> orderService.cancel(memberId, other), OrderErrorCode.STATE_CONFLICT);
        assertStock(skuId, 8, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action='CONFIRM'", other)).isEqualTo(1);
    }

    /**
     * 调整非零增量及原因必填，不允许负库存或破坏预占释放的上界
     */
    @Test
    void inventoryAdjustProtectsStockAndReleaseBoundsAndReturnsLogs() {
        String memberId = member();
        String skuId = product(9);
        String id = orderService.create(memberId, checkout(memberId, skuId, 2));
        adjust(skuId, -7, "盘点");
        assertStock(skuId, 0, 2);
        assertCode(() -> adjust(skuId, -1, "盘点"), InventoryErrorCode.STOCK_LIMIT);
        assertCode(() -> adjust(skuId, 0, "盘点"), InventoryErrorCode.ADJUST_INVALID);
        assertCode(() -> adjust(skuId, 1, "  "), InventoryErrorCode.ADJUST_INVALID);
        assertCode(() -> adjust(skuId, Integer.MAX_VALUE, "盘点"), InventoryErrorCode.STOCK_LIMIT);
        orderService.cancel(memberId, id);
        assertStock(skuId, 2, 0);
        InventoryQueryRequest query = new InventoryQueryRequest();
        query.setSkuId(skuId);
        assertThat(inventoryService.page(query).getTotal()).isEqualTo(1);
        assertThat(inventoryService.logs(query).getRecords()).hasSize(3).allSatisfy(log -> {
            assertThat(log.getCreateTime()).isNotNull();
            assertThat(log.getUpdateTime()).isNotNull();
            assertThat(log.getActionDesc()).isNotBlank();
        });
    }

    /**
     * 服务层拒绝重复规格数量越界与超长内容并持久化UTC到期时间
     */
    @Test
    void serviceValidationAndExpiryRemainStableWithoutWebValidation() {
        String memberId = member();
        String skuId = product(9);
        OrderCheckoutRequest input = checkout(memberId, skuId, 1);
        input.setItems(List.of(item(skuId, 1), item(skuId, 1)));
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.INVALID_REQUEST);
        input.setItems(List.of(item(skuId, 100)));
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.INVALID_REQUEST);
        input.setItems(List.of(item(skuId, 1)));
        input.setExpectedAmount(null);
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.INVALID_REQUEST);
        input.setExpectedAmount(1299L);
        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30).minusSeconds(1);
        String id = orderService.create(memberId, input);
        OrderVO detail = orderService.detail(memberId, id);
        assertThat(detail.getExpiresTime()).isAfterOrEqualTo(before).isBefore(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(31));
        assertThat(detail.getCreateTime()).isNotNull();
        assertThat(detail.getUpdateTime()).isNotNull();
        assertThat(orderService.options()).hasSize(6);
    }

    /**
     * 试算后的地址修改必须重新确认，新版本加入幂等内容校验
     */
    @Test
    void editedAddressRequiresConfirmationAndVersionParticipatesInIdempotency() {
        String memberId = member();
        String skuId = product(9);
        OrderCheckoutRequest input = checkout(memberId, skuId, 1);
        assertThat(orderService.preview(memberId, input).getAddress().getVersion()).isZero();
        jdbcTemplate.update("UPDATE shiwu_member_address SET recipient='修改收货人',version=version+1 WHERE id=?", input.getAddressId());
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.ADDRESS_CHANGED);
        assertStock(skuId, 9, 0);
        input.setAddressVersion(1);
        String id = orderService.create(memberId, input);
        assertThat(orderService.detail(memberId, id).getRecipient()).isEqualTo("修改收货人");
        input.setAddressVersion(0);
        assertCode(() -> orderService.create(memberId, input), OrderErrorCode.REQUEST_CONFLICT);
    }

    /**
     * 商品编辑同样保护可用加预占总量上界，失败回滚名称价格与版本
     */
    @Test
    void productEditingCannotExceedStockPlusReservedCapacity() {
        String skuId = product(7);
        String productId = jdbcTemplate.queryForObject("SELECT product_id FROM shiwu_product_sku WHERE id=?", String.class, skuId);
        String imageId = newId();
        jdbcTemplate.update("INSERT INTO shiwu_product_image (id,content_type,content) VALUES (?,'image/png',?)", imageId, new byte[]{1});
        jdbcTemplate.update("INSERT INTO shiwu_product_gallery (id,product_id,image_id,sort_order) VALUES (?,?,?,0)", newId(), productId, imageId);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET reserved_stock=2147483640 WHERE id=?", skuId);
        ProductVO original = productService.detail(productId, false);
        ProductSaveRequest input = new ProductSaveRequest();
        input.setId(productId);
        input.setVersion(0);
        input.setCategoryId(original.getCategoryId());
        input.setName("不应写入的新名称");
        input.setDescription("商品描述");
        input.setStatus("ON_SALE");
        input.setRecommended(0);
        input.setSortOrder(0);
        input.setPrice(1999);
        input.setStock(8);
        input.setImageIds(List.of(imageId));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.STOCK_LIMIT);
        ProductVO afterFailure = productService.detail(productId, false);
        assertThat(afterFailure.getName()).isEqualTo(original.getName());
        assertThat(afterFailure.getVersion()).isZero();
        assertThat(afterFailure.getPrice()).isEqualTo(1299);
        assertStock(skuId, 7, 2147483640);
        input.setStock(7);
        productService.save(input, "test");
        assertThat(productService.detail(productId, false).getVersion()).isEqualTo(1);
        assertStock(skuId, 7, 2147483640);
    }

    /**
     * 取消与支付确认的竞争必须由相同订单行锁裁决
     */
    @Test
    void paymentHookAndCancellationRaceUseTheSameOrderLock() throws Exception {
        String memberId = member();
        String skuId = product(9);
        String id = orderService.create(memberId, checkout(memberId, skuId, 1));
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> cancel = CompletableFuture.supplyAsync(() -> after(start, () -> orderService.cancel(memberId, id)));
        CompletableFuture<Integer> confirm = CompletableFuture.supplyAsync(() -> after(start, () -> transactionTemplate.executeWithoutResult(status -> {
            OrderVO locked = orderService.locked(id);
            orderService.transition(locked, OrderStatusEnum.PENDING_PAYMENT,
                    OrderStatusEnum.PENDING_SHIPMENT, memberId);
            inventoryService.confirm(id, memberId);
        })));
        start.countDown();
        assertThat(List.of(cancel.get(20, TimeUnit.SECONDS), confirm.get(20, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, OrderErrorCode.STATE_CONFLICT.getCode());
        String state = orderService.detail(memberId, id).getStatus();
        assertStock(skuId, "CANCELLED".equals(state) ? 9 : 8, 0);
        assertThat(count("SELECT COUNT(*) FROM shiwu_inventory_log WHERE order_id=? AND action IN ('CONFIRM','RELEASE')", id)).isEqualTo(1);
    }

    private String member() {
        String id = newId();
        jdbcTemplate.update("INSERT INTO shiwu_member_user (id,username) VALUES (?,?)", id, "member_" + id);
        return id;
    }

    private String product(int stock) {
        String categoryId = newId();
        String productId = newId();
        String skuId = newId();
        jdbcTemplate.update("INSERT INTO shiwu_product_category (id,name,status) VALUES (?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item (id,category_id,name,status) VALUES (?,?,?,'ON_SALE')", productId, categoryId, "测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku (id,product_id,price,stock) VALUES (?,?,1299,?)", skuId, productId, stock);
        return skuId;
    }

    private OrderCheckoutRequest checkout(String memberId, String skuId, int quantity) {
        MemberAddressSaveRequest address = new MemberAddressSaveRequest();
        address.setIsDefault(false);
        address.setRecipient("收货人");
        address.setPhone("13800138000");
        address.setProvince("广东省");
        address.setCity("深圳市");
        address.setDistrict("南山区");
        address.setDetailAddress("测试路1号");
        OrderCheckoutRequest input = new OrderCheckoutRequest();
        input.setAddressId(memberAddressService.save(memberId, address));
        input.setAddressVersion(memberAddressService.owned(memberId, input.getAddressId()).getVersion());
        input.setItems(List.of(item(skuId, quantity)));
        input.setExpectedAmount(1299L * quantity);
        input.setRequestKey(UUID.randomUUID().toString());
        return input;
    }

    private OrderItemRequest item(String skuId, int quantity) {
        OrderItemRequest input = new OrderItemRequest();
        input.setSkuId(skuId);
        input.setQuantity(quantity);
        return input;
    }

    private String cart(String memberId, String skuId, int quantity) {
        CartAddRequest input = new CartAddRequest();
        input.setSkuId(skuId);
        input.setQuantity(quantity);
        return cartService.add(memberId, input);
    }

    private void adjust(String skuId, int quantity, String reason) {
        InventoryAdjustRequest input = new InventoryAdjustRequest();
        input.setSkuId(skuId);
        input.setQuantity(quantity);
        input.setReason(reason);
        inventoryService.adjust(input, "test");
    }

    private void assertStock(String skuId, int stock, int reserved) {
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id=?", Integer.class, skuId)).isEqualTo(stock);
        assertThat(jdbcTemplate.queryForObject("SELECT reserved_stock FROM shiwu_product_sku WHERE id=?", Integer.class, skuId)).isEqualTo(reserved);
    }

    private long count(String sql, String id) {
        return jdbcTemplate.queryForObject(sql, Long.class, id);
    }

    private int after(CountDownLatch start, Runnable action) {
        await(start);
        try {
            action.run();
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private String createAfter(CountDownLatch start, String memberId, OrderCheckoutRequest input) {
        await(start);
        return orderService.create(memberId, input);
    }

    private void await(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void assertCode(Runnable action, ErrorCode errorCode) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(errorCode));
    }

    private String newId() {
        return Long.toString(IdGenerator.nextId());
    }
}
