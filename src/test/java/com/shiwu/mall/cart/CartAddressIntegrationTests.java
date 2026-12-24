package com.shiwu.mall.cart;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.dto.request.CartUpdateRequest;
import com.shiwu.mall.cart.dto.vo.CartItemVO;
import com.shiwu.mall.cart.dto.vo.CartVO;
import com.shiwu.mall.cart.exception.CartErrorCode;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.dto.request.MemberAddressVersionRequest;
import com.shiwu.mall.member.dto.vo.AddressVO;
import com.shiwu.mall.member.exception.MemberAddressErrorCode;
import com.shiwu.mall.member.service.MemberAddressService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用正式建表脚本验证共享数据库并发版本归属和业务限制
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class CartAddressIntegrationTests {

    @Autowired
    private CartService cartService;
    @Autowired
    private MemberAddressService memberAddressService;
    /**
     * 测试夹具通过数据库创建独立会员商品与状态变化
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 同一规格并发添加合并成一行且不存在丢失更新
     */
    @Test
    void concurrentAddsMergeSameSkuWithoutLostUpdates() throws Exception {
        String memberId = member();
        String skuId = product(99);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> addAfter(start, memberId, skuId, 3));
        CompletableFuture<String> second = CompletableFuture.supplyAsync(() -> addAfter(start, memberId, skuId, 4));
        start.countDown();
        assertThat(first.get()).isEqualTo(second.get());
        CartVO cartVO = cartService.list(memberId);
        assertThat(cartVO.getItems()).hasSize(1);
        assertThat(cartVO.getTotalQuantity()).isEqualTo(7);
        assertThat(cartVO.getSelectedQuantity()).isEqualTo(7);
        assertThat(cartVO.getSelectedAmount()).isEqualTo(7L * 1299);
        assertThat(cartVO.getItems().get(0).getVersion()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT stock FROM shiwu_product_sku WHERE id = ?", Integer.class, skuId)).isEqualTo(99);
    }

    /**
     * 两个并发数量编辑只有一个版本获胜
     */
    @Test
    void concurrentQuantityEditsRejectStaleVersion() throws Exception {
        String memberId = member();
        String itemId = add(memberId, product(99), 1);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> updateAfter(start, memberId, itemId, 3));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> updateAfter(start, memberId, itemId, 4));
        start.countDown();
        assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(0, 60005);
        assertThat(cartService.list(memberId).getItems().get(0).getVersion()).isEqualTo(1);
    }

    /**
     * 数量和库存校验累计值并且失败事务保持原值
     */
    @Test
    void quantityLimitsAndStockValidateAccumulatedQuantity() {
        String memberId = member();
        String skuId = product(5);
        String id = add(memberId, skuId, 4);
        assertCode(() -> add(memberId, skuId, 2), CartErrorCode.STOCK_INSUFFICIENT);
        assertCode(() -> add(memberId, skuId, 0), CartErrorCode.QUANTITY_INVALID);
        assertCode(() -> add(memberId, skuId, 100), CartErrorCode.QUANTITY_INVALID);
        assertCode(() -> update(memberId, id, 6, 0), CartErrorCode.STOCK_INSUFFICIENT);
        assertThat(cartService.list(memberId).getItems().get(0).getQuantity()).isEqualTo(4);
        String abundant = product(200);
        add(memberId, abundant, 99);
        assertCode(() -> add(memberId, abundant, 1), CartErrorCode.QUANTITY_INVALID);
    }

    /**
     * 下架停用库存不足和删除商品保留失效条目且不参与已选汇总
     */
    @Test
    void invalidGoodsStayVisibleWithoutContributingToTotals() {
        String memberId = member();
        String skuId = product(10);
        String id = add(memberId, skuId, 3);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET stock = 2 WHERE id = ?", skuId);
        CartVO lowStock = cartService.list(memberId);
        assertThat(lowStock.getItems().get(0).getValid()).isFalse();
        assertThat(lowStock.getSelectedAmount()).isZero();
        assertThat(lowStock.getTotalQuantity()).isEqualTo(3);
        assertCode(() -> cartService.selected(memberId, List.of(id)), CartErrorCode.SELECTION_INVALID);
        jdbcTemplate.update("UPDATE shiwu_product_category SET status = 0 WHERE id = (SELECT category_id FROM shiwu_product_item WHERE id = (SELECT product_id FROM shiwu_product_sku WHERE id = ?))", skuId);
        assertThat(cartService.list(memberId).getItems().get(0).getValid()).isFalse();
        jdbcTemplate.update("DELETE FROM shiwu_product_item WHERE id = (SELECT product_id FROM shiwu_product_sku WHERE id = ?)", skuId);
        CartItemVO missing = cartService.list(memberId).getItems().get(0);
        assertThat(missing.getName()).isNotNull();
        assertThat(missing.getSubtitle()).isNotNull();
        assertThat(missing.getCoverUrl()).isNotNull();
        assertThat(missing.getInvalidReason()).isNotBlank();
        assertThat(missing.getPrice()).isZero();
        assertThat(missing.getStock()).isZero();
        assertThat(missing.getValid()).isFalse();
        assertCode(() -> add(memberId, skuId, 1), CartErrorCode.PRODUCT_UNAVAILABLE);
    }

    /**
     * 所有购物车操作拒绝跨会员资源并支持结算选中校验
     */
    @Test
    void cartOperationsEnforceOwnershipAndSelectedState() {
        String owner = member();
        String attacker = member();
        String id = add(owner, product(10), 2);
        assertCode(() -> update(attacker, id, 1, 0), CartErrorCode.ITEM_NOT_FOUND);
        assertCode(() -> cartService.select(attacker, List.of(id), false), CartErrorCode.ITEM_NOT_FOUND);
        assertCode(() -> cartService.remove(attacker, List.of(id)), CartErrorCode.ITEM_NOT_FOUND);
        assertCode(() -> cartService.selected(attacker, List.of(id)), CartErrorCode.ITEM_NOT_FOUND);
        cartService.select(owner, List.of(id), false);
        assertCode(() -> cartService.selected(owner, List.of(id)), CartErrorCode.SELECTION_INVALID);
        cartService.select(owner, List.of(id), true);
        assertThat(cartService.selected(owner, List.of(id))).hasSize(1);
        cartService.consume(owner, List.of(id));
        assertThat(cartService.list(owner).getItems()).isEmpty();
    }

    /**
     * 达到一百种商品仍可增加已有规格但不能新增行
     */
    @Test
    void cartRowLimitStillAllowsExistingSkuIncrement() {
        String memberId = member();
        String existingSku = product(99);
        add(memberId, existingSku, 1);
        for (int index = 1; index < 100; index++) {
            add(memberId, product(99), 1);
        }
        assertCode(() -> add(memberId, product(99), 1), CartErrorCode.CART_LIMIT);
        add(memberId, existingSku, 1);
        assertThat(cartService.list(memberId).getItems()).hasSize(100);
        assertThat(cartService.list(memberId).getTotalQuantity()).isEqualTo(101);
    }

    /**
     * 并发首次保存与并发默认切换都只保留一个默认地址
     */
    @Test
    void concurrentAddressCreatesAndDefaultChangesKeepOneDefault() throws Exception {
        String memberId = member();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> addressAfter(start, memberId));
        CompletableFuture<String> second = CompletableFuture.supplyAsync(() -> addressAfter(start, memberId));
        start.countDown();
        first.get();
        second.get();
        assertThat(memberAddressService.list(memberId)).filteredOn(AddressVO::getIsDefault).hasSize(1);
        String third = memberAddressService.save(memberId, address());
        String fourth = memberAddressService.save(memberId, address());
        CountDownLatch switchStart = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> defaultAfter(switchStart, memberId, third));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> defaultAfter(switchStart, memberId, fourth));
        switchStart.countDown();
        assertThat(List.of(one.get(), two.get())).containsOnly(0);
        assertThat(memberAddressService.list(memberId)).filteredOn(AddressVO::getIsDefault).hasSize(1);
    }

    /**
     * 地址版本冲突和跨用户访问均不能改变数据删除默认稳定提升剩余地址
     */
    @Test
    void addressOwnershipVersionsAndDefaultPromotionAreEnforced() {
        String owner = member();
        String attacker = member();
        String first = memberAddressService.save(owner, address());
        String second = memberAddressService.save(owner, address());
        String third = memberAddressService.save(owner, address());
        MemberAddressSaveRequest edit = address();
        edit.setId(first);
        edit.setVersion(0);
        edit.setRecipient("  修改收货人  ");
        memberAddressService.save(owner, edit);
        assertThat(memberAddressService.owned(owner, first).getRecipient()).isEqualTo("修改收货人");
        assertCode(() -> memberAddressService.save(owner, edit), MemberAddressErrorCode.VERSION_CONFLICT);
        assertCode(() -> memberAddressService.owned(attacker, first), MemberAddressErrorCode.ADDRESS_NOT_FOUND);
        assertCode(() -> memberAddressService.save(attacker, edit), MemberAddressErrorCode.ADDRESS_NOT_FOUND);
        assertCode(() -> memberAddressService.delete(attacker, addressVersion(first, 1)), MemberAddressErrorCode.ADDRESS_NOT_FOUND);
        assertCode(() -> memberAddressService.makeDefault(attacker, addressVersion(first, 1)), MemberAddressErrorCode.ADDRESS_NOT_FOUND);
        assertCode(() -> memberAddressService.delete(owner, addressVersion(first, 0)), MemberAddressErrorCode.VERSION_CONFLICT);
        memberAddressService.delete(owner, addressVersion(first, 1));
        assertThat(memberAddressService.owned(owner, second).getIsDefault()).isTrue();
        assertThat(memberAddressService.owned(owner, third).getIsDefault()).isFalse();
    }

    /**
     * 地址容量上限和服务层空白及格式校验不能绕过
     */
    @Test
    void addressLimitAndValidationAreEnforced() {
        String memberId = member();
        for (int index = 0; index < 20; index++) {
            memberAddressService.save(memberId, address());
        }
        assertCode(() -> memberAddressService.save(memberId, address()), MemberAddressErrorCode.ADDRESS_LIMIT);
        MemberAddressSaveRequest invalid = address();
        invalid.setDetailAddress("   ");
        assertCode(() -> memberAddressService.save(memberId, invalid), MemberAddressErrorCode.ADDRESS_INVALID);
        invalid.setDetailAddress("详细地址");
        invalid.setPhone("123");
        assertCode(() -> memberAddressService.save(memberId, invalid), MemberAddressErrorCode.ADDRESS_INVALID);
    }

    /**
     * 商品依赖数据库故障必须向上传递不能伪装成失效商品
     */
    @Test
    void databaseFailureIsNotConvertedToInvalidGoods() {
        String memberId = member();
        add(memberId, product(10), 1);
        jdbcTemplate.execute("ALTER TABLE shiwu_product_sku RENAME TO shiwu_product_sku_temporarily_unavailable");
        try {
            assertThatThrownBy(() -> cartService.list(memberId)).isInstanceOf(DataAccessException.class);
        } finally {
            jdbcTemplate.execute("ALTER TABLE shiwu_product_sku_temporarily_unavailable RENAME TO shiwu_product_sku");
        }
    }

    /**
     * 历史可空字段按失效条目处理并保持接口字段类型稳定
     */
    @Test
    void nullableHistoricalFieldsDoNotBreakCartProjection() {
        String memberId = member();
        String skuId = product(10);
        String id = add(memberId, skuId, 1);
        jdbcTemplate.update("UPDATE shiwu_cart_item SET selected = NULL, quantity = NULL WHERE id = ?", id);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET stock = NULL, price = NULL WHERE id = ?", skuId);
        CartItemVO item = cartService.list(memberId).getItems().get(0);
        assertThat(item.getSelected()).isFalse();
        assertThat(item.getValid()).isFalse();
        assertThat(item.getQuantity()).isZero();
        assertThat(item.getPrice()).isZero();
        assertThat(item.getStock()).isZero();
    }

    private String member() {
        String id = Long.toString(IdGenerator.nextId());
        jdbcTemplate.update("INSERT INTO shiwu_member_user (id, username) VALUES (?, ?)", id, "member_" + id);
        return id;
    }

    private String product(int stock) {
        String categoryId = Long.toString(IdGenerator.nextId());
        String productId = Long.toString(IdGenerator.nextId());
        String skuId = Long.toString(IdGenerator.nextId());
        jdbcTemplate.update("INSERT INTO shiwu_product_category (id, name, status) VALUES (?, ?, 1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item (id, category_id, name, status) VALUES (?, ?, ?, 'ON_SALE')", productId, categoryId, "测试商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku (id, product_id, price, stock) VALUES (?, ?, 1299, ?)", skuId, productId, stock);
        return skuId;
    }

    private String add(String memberId, String skuId, int quantity) {
        CartAddRequest input = new CartAddRequest();
        input.setSkuId(skuId);
        input.setQuantity(quantity);
        return cartService.add(memberId, input);
    }

    private void update(String memberId, String id, int quantity, int version) {
        CartUpdateRequest input = new CartUpdateRequest();
        input.setId(id);
        input.setQuantity(quantity);
        input.setVersion(version);
        cartService.update(memberId, input);
    }

    private MemberAddressSaveRequest address() {
        MemberAddressSaveRequest input = new MemberAddressSaveRequest();
        input.setRecipient("收货人");
        input.setPhone("13800138000");
        input.setProvince("广东省");
        input.setCity("深圳市");
        input.setDistrict("南山区");
        input.setDetailAddress("测试路1号");
        input.setIsDefault(false);
        return input;
    }

    private MemberAddressVersionRequest addressVersion(String id, int version) {
        MemberAddressVersionRequest input = new MemberAddressVersionRequest();
        input.setId(id);
        input.setVersion(version);
        return input;
    }

    private String addAfter(CountDownLatch start, String memberId, String skuId, int quantity) {
        await(start);
        return add(memberId, skuId, quantity);
    }

    private int updateAfter(CountDownLatch start, String memberId, String id, int quantity) {
        await(start);
        return code(() -> update(memberId, id, quantity, 0));
    }

    private String addressAfter(CountDownLatch start, String memberId) {
        await(start);
        return memberAddressService.save(memberId, address());
    }

    private int defaultAfter(CountDownLatch start, String memberId, String id) {
        await(start);
        return code(() -> memberAddressService.makeDefault(memberId, addressVersion(id, 0)));
    }

    private void await(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private int code(Runnable action) {
        try {
            action.run();
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
