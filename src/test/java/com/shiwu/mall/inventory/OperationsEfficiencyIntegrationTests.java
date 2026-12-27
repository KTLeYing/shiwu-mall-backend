package com.shiwu.mall.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.inventory.controller.admin.AdminInventoryController;
import com.shiwu.mall.product.controller.admin.AdminProductController;
import com.shiwu.mall.inventory.dto.request.InventoryQueryRequest;
import com.shiwu.mall.inventory.dto.request.InventoryWarningRequest;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.inventory.service.InventoryWarningService;
import com.shiwu.mall.product.dto.request.ProductBatchItemRequest;
import com.shiwu.mall.product.dto.request.ProductBatchStatusRequest;
import com.shiwu.mall.product.service.ProductBatchService;

import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证预警阈值边界、数据库并发版本与批量操作的逐项事务
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql"
})
class OperationsEfficiencyIntegrationTests {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private InventoryWarningService inventoryWarningService;
    @Autowired
    private ProductBatchService productBatchService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private Validator validator;

    @Autowired
    private AdminInventoryController adminInventoryController;

    @Autowired
    private AdminProductController adminProductController;

    private final List<String> fixtureIds = new ArrayList<>();

    /**
     * 仅清理当前测试的商品与预警配置
     */
    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (String id : fixtureIds) {
            jdbcTemplate.update("DELETE FROM shiwu_inventory_warning WHERE sku_id=?", id);
            jdbcTemplate.update("DELETE FROM shiwu_product_sku WHERE id=?", id);
            jdbcTemplate.update("DELETE FROM shiwu_product_item WHERE id=?", id);
            jdbcTemplate.update("DELETE FROM shiwu_product_category WHERE id=?", id);
        }
    }

    /**
     * 阈值采用包含边界，停用规格和配置不会产生低库存
     */
    @Test
    void warningBoundaryAndPaginationStayConsistent() {
        String id = fixture(5);
        InventoryQueryRequest query = new InventoryQueryRequest();
        query.setSkuId(id);
        assertThat(inventoryService.page(query).getRecords().get(0).getWarningEnabled()).isFalse();
        inventoryWarningService.save(warning(id, 5, 0), "test");
        query.setLowStockOnly(true);
        assertThat(inventoryService.page(query).getTotal()).isEqualTo(1);
        assertThat(inventoryService.page(query).getRecords().get(0).getLowStock()).isTrue();
        inventoryWarningService.save(warning(id, 4, 1), "test");
        assertThat(inventoryService.page(query).getTotal()).isZero();
        assertThat(inventoryService.page(query).getRecords()).isEmpty();
        assertThatThrownBy(() -> inventoryWarningService.save(warning(id, 6, 1), "test")).isInstanceOf(BusinessException.class);
        InventoryWarningRequest disabled = warning(id, 6, 2);
        disabled.setEnabled(false);
        inventoryWarningService.save(disabled, "test");
        assertThat(inventoryService.page(query).getTotal()).isZero();
        inventoryWarningService.save(warning(id, 6, 3), "test");
        jdbcTemplate.update("UPDATE shiwu_product_sku SET status=0 WHERE id=?", id);
        assertThat(inventoryService.page(query).getTotal()).isZero();
        assertThat(validator.validate(warning(id, -1, 4))).isNotEmpty();
    }

    /**
     * 首次配置竞争由共享规格行锁串行，只能一个请求使用初始版本成功
     */
    @Test
    void concurrentFirstWarningSaveRejectsStaleVersion() {
        String id = fixture(0);
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Boolean>> attempts = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            attempts.add(CompletableFuture.supplyAsync(() -> {
                try {
                    start.await();
                    inventoryWarningService.save(warning(id, 0, 0), "test");
                    return true;
                } catch (BusinessException exception) {
                    return false;
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }));
        }
        start.countDown();
        assertThat(attempts.stream().map(CompletableFuture::join).filter(Boolean::booleanValue).count()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_inventory_warning WHERE sku_id=?", Long.class, id)).isEqualTo(1);
    }

    /**
     * 不同规格首次配置不锁缺失唯一键，避免相邻键间隙锁互相等待
     */
    @Test
    void differentSkuWarningsCanBeCreatedConcurrently() {
        String first = fixture(2);
        String second = fixture(3);
        var firstSave = CompletableFuture.runAsync(() -> inventoryWarningService.save(warning(first, 2, 0), "test"));
        var secondSave = CompletableFuture.runAsync(() -> inventoryWarningService.save(warning(second, 3, 0), "test"));
        CompletableFuture.allOf(firstSave, secondSave).join();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_inventory_warning WHERE sku_id IN (?,?)", Long.class, first, second)).isEqualTo(2);
    }

    /**
     * 商品批量修改允许部分成功并保留过期版本的原状态
     */
    @Test
    void batchStatusCommitsOnlySuccessfulItems() {
        String good = fixture(1);
        String stale = fixture(1);
        ProductBatchStatusRequest input = new ProductBatchStatusRequest();
        input.setStatus("OFF_SALE");
        input.setItems(List.of(item(good, 0), item(stale, 1), item(Long.toString(IdGenerator.nextId()), 0)));
        assertThat(validator.validate(input)).isEmpty();
        var results = productBatchService.changeStatus(input, "test");
        assertThat(results).hasSize(3);
        assertThat(results.get(0).getCode()).isZero();
        assertThat(results.get(1).getCode()).isEqualTo(50009);
        assertThat(results.get(2).getCode()).isEqualTo(50000);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_product_item WHERE id=?", String.class, good)).isEqualTo("OFF_SALE");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM shiwu_product_item WHERE id=?", String.class, stale)).isEqualTo("ON_SALE");
        input.setItems(List.of(item(stale, 0), item(stale, 0)));
        assertThatThrownBy(() -> productBatchService.changeStatus(input, "test")).isInstanceOf(BusinessException.class);
    }

    /**
     * 批量全成功与一百项上限均受协议校验约束
     */
    @Test
    void batchSuccessAndSizeBoundaries() {
        ProductBatchStatusRequest input = new ProductBatchStatusRequest();
        input.setStatus("OFF_SALE");
        input.setItems(List.of(item(fixture(1), 0), item(fixture(1), 0)));
        assertThat(productBatchService.changeStatus(input, "test")).allMatch(result -> result.getCode() == 0);
        List<ProductBatchItemRequest> items = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            items.add(item(Long.toString(IdGenerator.nextId()), 0));
        }
        input.setItems(items);
        assertThat(validator.validate(input)).isEmpty();
        items.add(item(Long.toString(IdGenerator.nextId()), 0));
        assertThat(validator.validate(input)).isNotEmpty();
    }

    /**
     * 只有查询权限的账号不能修改预警或批量上下架
     */
    @Test
    void readOnlyAuthoritiesCannotPerformNewWrites() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("reader", "unused",
                List.of(new SimpleGrantedAuthority("inventory:read"), new SimpleGrantedAuthority("product:read"))));
        assertThatThrownBy(() -> adminInventoryController.saveWarning(warning("1", 0, 0), new SessionPrincipal(), new MockHttpServletRequest()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminProductController.batchStatus(new ProductBatchStatusRequest(), new SessionPrincipal(), new MockHttpServletRequest()))
                .isInstanceOf(AccessDeniedException.class);
    }

    /**
     * 建立不依赖真实业务数据的商品与规格
     */
    private String fixture(int stock) {
        String id = Long.toString(IdGenerator.nextId());
        fixtureIds.add(id);
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", id, "efficiency_" + id);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status,version) VALUES(?,?,?,'ON_SALE',0)", id, id, "efficiency_" + id);
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,name,stock,status) VALUES(?,?,?, ?,1)", id, id, "默认规格", stock);
        return id;
    }

    /**
     * 创建带版本的预警配置请求
     */
    private InventoryWarningRequest warning(String id, int threshold, int version) {
        InventoryWarningRequest input = new InventoryWarningRequest();
        input.setSkuId(id);
        input.setThreshold(threshold);
        input.setEnabled(true);
        input.setVersion(version);
        return input;
    }

    /**
     * 创建商品批量处理条目
     */
    private ProductBatchItemRequest item(String id, int version) {
        ProductBatchItemRequest input = new ProductBatchItemRequest();
        input.setId(id);
        input.setVersion(version);
        return input;
    }
}
