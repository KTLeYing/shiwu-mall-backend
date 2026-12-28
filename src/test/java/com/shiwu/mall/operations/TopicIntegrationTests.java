package com.shiwu.mall.operations;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.operations.dto.request.TopicDeleteRequest;
import com.shiwu.mall.operations.dto.request.TopicSaveRequest;
import com.shiwu.mall.operations.dto.vo.TopicProductVO;
import com.shiwu.mall.operations.exception.TopicErrorCode;
import com.shiwu.mall.operations.service.TopicService;
import com.shiwu.mall.product.service.ProductImageService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * 真实Mapper与事务验证专题边界、商品可见性、回滚及并发版本
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/topic_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/topic_init.sql"
})
class TopicIntegrationTests {

    @Autowired
    private TopicService topicService;
    @Autowired
    private ProductImageService productImageService;
    /**
     * 仅用于独立测试夹具和数据库结果断言
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @MockitoBean(name = "topicClock")
    private Clock topicClock;

    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");

    /**
     * 每个场景隔离专题配置并固定UTC时刻
     */
    @BeforeEach
    void prepare() {
        jdbcTemplate.update("DELETE FROM shiwu_operations_topic_product");
        jdbcTemplate.update("DELETE FROM shiwu_operations_topic");
        when(topicClock.instant()).thenReturn(NOW);
        authorize();
    }

    /**
     * 清除线程身份，不影响其他测试
     */
    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 开始时刻包含、结束时刻排除，未来过期及禁用均拒绝详情和封面
     */
    @Test
    void utcBoundaryAndDisabledTopicsRejectDetailAndCover() throws Exception {
        TopicSaveRequest input = input(List.of(product(category(), "ON_SALE", 1)));
        String id = topicService.save(input, "1");
        assertThat(topicService.publicList()).extracting(item -> item.getId()).containsExactly(id);
        assertThat(topicService.publicImage(id).getContent()).isNotEmpty();
        when(topicClock.instant()).thenReturn(NOW.minusSeconds(1));
        unavailable(id);
        when(topicClock.instant()).thenReturn(NOW.plusSeconds(60));
        unavailable(id);
        when(topicClock.instant()).thenReturn(NOW);
        input.setId(id);
        input.setVersion(0);
        input.setStatus(0);
        topicService.save(input, "1");
        unavailable(id);
    }

    /**
     * 保持配置顺序并动态过滤完整分类链、下架、停用SKU与删除商品
     */
    @Test
    void productOrderVisibilityAndDeletedAssociationRemainEditable() throws Exception {
        String parent = category();
        String category = category();
        jdbcTemplate.update("UPDATE shiwu_product_category SET parent_id=? WHERE id=?", parent, category);
        String first = product(category, "ON_SALE", 1);
        String second = product(category, "ON_SALE", 1);
        String off = product(category, "OFF_SALE", 1);
        String disabledSku = product(category, "ON_SALE", 0);
        String oldDefinition = product(category, "ON_SALE", 1);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET spec_key='obsolete' WHERE product_id=?", oldDefinition);
        assertThat(topicService.productOptions(oldDefinition)).isEmpty();
        TopicSaveRequest input = input(List.of(second, off, first, disabledSku));
        String id = topicService.save(input, "1");
        assertThat(topicService.publicDetail(id).getProducts()).extracting(item -> item.getId()).containsExactly(second, first);
        assertThat(topicService.productOptions(second)).extracting(TopicProductVO::getId).contains(second);
        jdbcTemplate.update("UPDATE shiwu_product_category SET status=0 WHERE id=?", parent);
        assertThat(topicService.publicDetail(id).getProducts()).isEmpty();
        jdbcTemplate.update("UPDATE shiwu_product_category SET status=1 WHERE id=?", parent);
        jdbcTemplate.update("DELETE FROM shiwu_product_item WHERE id=?", second);
        assertThat(topicService.publicDetail(id).getProducts()).extracting(item -> item.getId()).containsExactly(first);
        assertThat(topicService.detail(id).getProducts()).filteredOn(item -> item.getId().equals(second))
                .extracting(TopicProductVO::getName).containsExactly("已删除商品");
        input.setId(id);
        input.setVersion(0);
        input.setProductIds(List.of(first));
        topicService.save(input, "1");
        assertThat(topicService.detail(id).getProductIds()).containsExactly(first);
    }

    /**
     * 数量、重复、图片与商品校验失败不写入；外层事务失败回滚主体与关联
     */
    @Test
    void validatesLimitsAndRollsBackTopicAndRelations() throws Exception {
        String product = product(category(), "ON_SALE", 1);
        TopicSaveRequest input = input(List.of(product, product));
        code(() -> topicService.save(input, "1"), TopicErrorCode.INVALID_REQUEST);
        input.setProductIds(List.of(product));
        input.setImageId(id());
        code(() -> topicService.save(input, "1"), TopicErrorCode.IMAGE_NOT_FOUND);
        input.setImageId(image());
        input.setProductIds(List.of(id()));
        code(() -> topicService.save(input, "1"), TopicErrorCode.PRODUCT_NOT_FOUND);
        List<String> tooMany = new ArrayList<>();
        for (int index = 0; index < 51; index++) {
            tooMany.add(id());
        }
        input.setProductIds(tooMany);
        code(() -> topicService.save(input, "1"), TopicErrorCode.INVALID_REQUEST);
        input.setProductIds(List.of(product));
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            topicService.save(input, "1");
            throw new IllegalStateException("测试事务回滚");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_operations_topic", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_operations_topic_product", Integer.class)).isZero();
        List<String> fifty = new ArrayList<>();
        for (int index = 0; index < 50; index++) {
            fifty.add(product(category(), "ON_SALE", 1));
        }
        input.setProductIds(fifty);
        assertThat(topicService.publicDetail(topicService.save(input, "1")).getProducts()).hasSize(50);
    }

    /**
     * 两个编辑者同一版本仅一个成功，删除同样检查版本与整数上界
     */
    @Test
    void concurrentVersionsAndDeleteAreProtected() throws Exception {
        TopicSaveRequest input = input(List.of(product(category(), "ON_SALE", 1)));
        String id = topicService.save(input, "1");
        input.setId(id);
        input.setVersion(0);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> saveCode(input));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> saveCode(input));
        assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, 120002);
        TopicDeleteRequest deletion = new TopicDeleteRequest();
        deletion.setId(id);
        deletion.setVersion(0);
        code(() -> topicService.delete(deletion, "1"), TopicErrorCode.VERSION_CONFLICT);
        jdbcTemplate.update("UPDATE shiwu_operations_topic SET version=? WHERE id=?", Integer.MAX_VALUE, id);
        input.setVersion(Integer.MAX_VALUE);
        code(() -> topicService.save(input, "1"), TopicErrorCode.VERSION_CONFLICT);
        jdbcTemplate.update("UPDATE shiwu_operations_topic SET version=1 WHERE id=?", id);
        deletion.setVersion(1);
        topicService.delete(deletion, "1");
        assertThat(topicService.list(null, null)).isEmpty();
    }

    /**
     * 总量公共锁使两个同时新增只有一个占用最后名额，公开始终最多六条
     */
    @Test
    void concurrentCreatesHonorPersistentHundredLimitAndPublicSixLimit() throws Exception {
        TopicSaveRequest input = input(List.of(product(category(), "ON_SALE", 1)));
        for (int index = 0; index < 99; index++) {
            jdbcTemplate.update("INSERT INTO shiwu_operations_topic(id,title,status,starts_at,ends_at) VALUES(?,'边界',1,?,?)",
                    id(), input.getStartsAt(), input.getEndsAt());
        }
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> saveCode(input));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> saveCode(input));
        assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(0, 120003);
        assertThat(topicService.list(null, null)).hasSize(100);
        assertThat(topicService.publicList()).hasSize(6);
    }

    /**
     * 图片真实内容验证、重编码与5MB上限
     */
    @Test
    void imagesRejectSpoofedTypesAndOversizeAndReencode() throws Exception {
        assertThatThrownBy(() -> productImageService.upload(new MockMultipartFile("file", "cover.png", "image/png",
                "<svg/>".getBytes()), "1")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> productImageService.upload(new MockMultipartFile("file", "large.png", "image/png",
                new byte[5 * 1024 * 1024 + 1]), "1")).isInstanceOf(BusinessException.class);
        assertThat(productImageService.image(image()).getContentType()).isEqualTo("image/png");
    }

    private void unavailable(String id) {
        assertThat(topicService.publicList()).isEmpty();
        code(() -> topicService.publicDetail(id), TopicErrorCode.TOPIC_NOT_FOUND);
        code(() -> topicService.publicImage(id), TopicErrorCode.TOPIC_NOT_FOUND);
    }

    private int saveCode(TopicSaveRequest input) {
        authorize();
        try {
            topicService.save(input, "1");
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authorize() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test", "",
                List.of(new SimpleGrantedAuthority("operations:topic:read"), new SimpleGrantedAuthority("operations:topic:write"))));
    }

    private TopicSaveRequest input(List<String> products) throws Exception {
        TopicSaveRequest input = new TopicSaveRequest();
        input.setTitle("专题");
        input.setDescription("专题介绍");
        input.setImageId(image());
        input.setStatus(1);
        input.setSortOrder(0);
        input.setStartsAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        input.setEndsAt(input.getStartsAt().plusSeconds(60));
        input.setProductIds(products);
        return input;
    }

    private String image() throws Exception {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", content);
        return productImageService.upload(new MockMultipartFile("file", "wrong.txt", "text/plain", content.toByteArray()), "1").getId();
    }

    private String category() {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", id, id);
        return id;
    }

    private String product(String category, String status, int skuStatus) {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,?)", id, category, id, status);
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,status,price,stock) VALUES(?,?,?,100,1)", id(), id, skuStatus);
        return id;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private void code(Runnable operation, TopicErrorCode code) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
