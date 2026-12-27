package com.shiwu.mall.review;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.exception.ErrorCode;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.review.dto.request.ReviewModerateRequest;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewReplyRequest;
import com.shiwu.mall.review.dto.request.ReviewSubmitRequest;
import com.shiwu.mall.review.dto.vo.ReviewVO;
import com.shiwu.mall.review.exception.ReviewErrorCode;
import com.shiwu.mall.review.service.AdminReviewService;
import com.shiwu.mall.review.service.ReviewService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正式Mapper事务验证明细评价归属快照幂等并发与后台版本
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/review_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/review_init.sql"
})
class ReviewIntegrationTests {

    @Autowired
    private ReviewService reviewService;
    @Autowired
    private AdminReviewService adminReviewService;
    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 仅用于独立业务夹具和历史空值数据
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 清理当前测试线程认证
     */
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 非本人和未完成订单先拒绝，两个规格按订单快照独立评价
     */
    @Test
    void ownershipCompletionAndSkuSnapshotsAreEnforced() {
        Fixture fixture = fixture();
        String attacker = id();
        assertCode(() -> reviewService.eligible(attacker, fixture.orderId()), ReviewErrorCode.ORDER_NOT_FOUND);
        assertCode(() -> reviewService.submit(attacker, submit(fixture.firstItem(), 5)), ReviewErrorCode.ORDER_NOT_FOUND);
        jdbcTemplate.update("UPDATE shiwu_order_info SET status='SHIPPED' WHERE id=?", fixture.orderId());
        assertCode(() -> reviewService.eligible(fixture.memberId(), fixture.orderId()), ReviewErrorCode.ORDER_NOT_COMPLETED);
        assertCode(() -> reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5)), ReviewErrorCode.ORDER_NOT_COMPLETED);
        jdbcTemplate.update("UPDATE shiwu_order_info SET status='COMPLETED' WHERE id=?", fixture.orderId());
        assertThat(reviewService.eligible(fixture.memberId(), fixture.orderId())).allMatch(item -> !item.isReviewed());
        reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5));
        reviewService.submit(fixture.memberId(), submit(fixture.secondItem(), 3));
        jdbcTemplate.update("UPDATE shiwu_product_item SET name='商品已更名' WHERE id=?", fixture.productId());
        assertThat(reviewService.mine(fixture.memberId(), new ReviewQueryRequest()).getRecords())
                .extracting(ReviewVO::getSkuName).containsExactlyInAnyOrder("颜色：红色", "颜色：蓝色");
        assertThat(reviewService.mine(fixture.memberId(), new ReviewQueryRequest()).getRecords())
                .extracting(ReviewVO::getProductName).containsOnly("下单商品快照");
        assertThat(reviewService.eligible(fixture.memberId(), fixture.orderId())).allMatch(item -> item.isReviewed());
    }

    /**
     * 同内容归一化重放返回原ID，不同内容冲突，唯一明细并发只写一条
     */
    @Test
    void replayAndConcurrentUniqueItemAreSerializedByParentOrder() throws Exception {
        Fixture fixture = fixture();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> after(start, fixture));
        CompletableFuture<String> second = CompletableFuture.supplyAsync(() -> after(start, fixture));
        start.countDown();
        String id = first.get(15, TimeUnit.SECONDS);
        assertThat(second.get(15, TimeUnit.SECONDS)).isEqualTo(id);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_review_record WHERE order_item_id=?", Long.class, fixture.firstItem())).isEqualTo(1);
        ReviewSubmitRequest replay = submit(fixture.firstItem(), 5);
        replay.setContent("  很好 <b>纯文本</b>  ");
        assertThat(reviewService.submit(fixture.memberId(), replay)).isEqualTo(id);
        replay.setContent("不同内容");
        assertCode(() -> reviewService.submit(fixture.memberId(), replay), ReviewErrorCode.REQUEST_CONFLICT);
        assertCode(() -> reviewService.submit(id(), submit(fixture.firstItem(), 5)), ReviewErrorCode.ORDER_NOT_FOUND);
    }

    /**
     * 公开字段白名单、隐藏聚合、本人历史及回复版本互相隔离
     */
    @Test
    void publicProjectionModerationAggregationAndReplyVersionsAreSafe() throws Exception {
        Fixture fixture = fixture();
        String first = reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5));
        reviewService.submit(fixture.memberId(), submit(fixture.secondItem(), 3));
        var pageVO = reviewService.product(fixture.productId(), new ReviewQueryRequest());
        assertThat(pageVO.getReviewCount()).isEqualTo(2);
        assertThat(pageVO.getAverageRating()).isEqualTo(4);
        var publicJson = objectMapper.valueToTree(pageVO.getRecords().get(0));
        assertThat(publicJson.properties().stream().map(entry -> entry.getKey()).toList()).containsExactlyInAnyOrder(
                "id", "productId", "productName", "skuName", "rating", "content", "nickname", "reply", "replyTime", "createTime", "updateTime");
        assertThat(publicJson.get("nickname").asText()).isEqualTo("测***");
        assertThat(publicJson.get("replyTime").isNull()).isTrue();
        authenticate("review:read", "review:moderate", "review:reply");
        adminReviewService.reply(reply(first, 0), "test-admin");
        assertCode(() -> adminReviewService.moderate(moderate(first, 0, "HIDDEN"), "test-admin"), ReviewErrorCode.VERSION_CONFLICT);
        adminReviewService.moderate(moderate(first, 1, "HIDDEN"), "test-admin");
        assertCode(() -> adminReviewService.reply(reply(first, 1), "test-admin"), ReviewErrorCode.VERSION_CONFLICT);
        assertThat(reviewService.product(fixture.productId(), new ReviewQueryRequest()).getAverageRating()).isEqualTo(3);
        assertThat(reviewService.product(fixture.productId(), new ReviewQueryRequest()).getReviewCount()).isEqualTo(1);
        var ownPageVO = reviewService.mine(fixture.memberId(), new ReviewQueryRequest());
        assertThat(ownPageVO.getRecords()).hasSize(2);
        assertThat(objectMapper.writeValueAsString(ownPageVO)).doesNotContain("moderationReason", "管理敏感原因", "memberId");
        ReviewQueryRequest query = new ReviewQueryRequest();
        query.setKeyword("纯文本");
        query.setStatus("HIDDEN");
        assertThat(adminReviewService.page(query).getRecords()).hasSize(1);
        assertThat(adminReviewService.page(query).getRecords().get(0).getReply()).isEqualTo("感谢反馈 <script>纯文本</script>");
        jdbcTemplate.update("UPDATE shiwu_product_item SET status='OFF_SALE' WHERE id=?", fixture.productId());
        assertCode(() -> reviewService.product(fixture.productId(), new ReviewQueryRequest()), ProductErrorCode.PRODUCT_NOT_FOUND);
        assertThat(reviewService.mine(fixture.memberId(), new ReviewQueryRequest()).getTotal()).isEqualTo(2);
        jdbcTemplate.update("UPDATE shiwu_review_record SET create_time=NULL,update_time=NULL WHERE id=?", first);
        assertThat(reviewService.mine(fixture.memberId(), new ReviewQueryRequest()).getRecords().stream().filter(item -> first.equals(item.getId())).findFirst().orElseThrow().getCreateTime()).isNull();
    }

    /**
     * 服务层仍校验参数和权限，不依赖控制器隐藏入口
     */
    @Test
    void serviceValidationAndAdminPermissionsCannotBeBypassed() {
        Fixture fixture = fixture();
        ReviewSubmitRequest input = submit(fixture.firstItem(), 0);
        assertCode(() -> reviewService.submit(fixture.memberId(), input), ReviewErrorCode.INVALID_REQUEST);
        input.setRating(6);
        assertCode(() -> reviewService.submit(fixture.memberId(), input), ReviewErrorCode.INVALID_REQUEST);
        input.setRating(5);
        input.setContent(" ");
        assertCode(() -> reviewService.submit(fixture.memberId(), input), ReviewErrorCode.INVALID_REQUEST);
        input.setContent("字".repeat(1001));
        assertCode(() -> reviewService.submit(fixture.memberId(), input), ReviewErrorCode.INVALID_REQUEST);
        String reviewId = reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5));
        authenticate("review:read");
        assertThat(adminReviewService.options()).extracting(option -> option.getCode()).containsExactly("VISIBLE", "HIDDEN");
        assertThatThrownBy(() -> adminReviewService.reply(reply(reviewId, 0), "test-admin")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminReviewService.moderate(moderate(reviewId, 0, "HIDDEN"), "test-admin")).isInstanceOf(AccessDeniedException.class);
        authenticate("review:reply", "review:moderate");
        assertThatThrownBy(() -> adminReviewService.page(new ReviewQueryRequest())).isInstanceOf(AccessDeniedException.class);
        ReviewReplyRequest missingVersion = reply(reviewId, 0);
        missingVersion.setVersion(null);
        assertCode(() -> adminReviewService.reply(missingVersion, "test-admin"), ReviewErrorCode.INVALID_REQUEST);
        ReviewModerateRequest missingReason = moderate(reviewId, 0, "HIDDEN");
        missingReason.setReason("   ");
        assertCode(() -> adminReviewService.moderate(missingReason, "test-admin"), ReviewErrorCode.INVALID_REQUEST);
    }

    /**
     * 隐藏全部评价后聚合归零，恢复后重新参与统计
     */
    @Test
    void hidingLastReviewReturnsZeroAndRestoringReincludesIt() {
        Fixture fixture = fixture();
        String reviewId = reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5));
        authenticate("review:moderate");
        adminReviewService.moderate(moderate(reviewId, 0, "HIDDEN"), "test-admin");
        var hidden = reviewService.product(fixture.productId(), new ReviewQueryRequest());
        assertThat(hidden.getRecords()).isEmpty();
        assertThat(hidden.getAverageRating()).isZero();
        assertThat(hidden.getReviewCount()).isZero();
        adminReviewService.moderate(moderate(reviewId, 1, "VISIBLE"), "test-admin");
        assertThat(reviewService.product(fixture.productId(), new ReviewQueryRequest()).getAverageRating()).isEqualTo(5);
    }

    private String after(CountDownLatch start, Fixture fixture) {
        try {
            start.await();
            return reviewService.submit(fixture.memberId(), submit(fixture.firstItem(), 5));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private ReviewSubmitRequest submit(String orderItemId, int rating) {
        ReviewSubmitRequest input = new ReviewSubmitRequest();
        input.setOrderItemId(orderItemId);
        input.setRating(rating);
        input.setContent("很好 <b>纯文本</b>");
        return input;
    }

    private ReviewReplyRequest reply(String id, int version) {
        ReviewReplyRequest input = new ReviewReplyRequest();
        input.setId(id);
        input.setVersion(version);
        input.setReply(" 感谢反馈 <script>纯文本</script> ");
        return input;
    }

    private ReviewModerateRequest moderate(String id, int version, String status) {
        ReviewModerateRequest input = new ReviewModerateRequest();
        input.setId(id);
        input.setVersion(version);
        input.setStatus(status);
        input.setReason("管理敏感原因");
        return input;
    }

    private Fixture fixture() {
        String memberId = id();
        String categoryId = id();
        String productId = id();
        String orderId = id();
        String first = id();
        String second = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username,nickname) VALUES(?,?,?)", memberId, "review_" + memberId, "测试昵称隐私");
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "当前商品名称");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,10)", id(), productId);
        jdbcTemplate.update("INSERT INTO shiwu_order_info(id,member_id,order_no,status) VALUES(?,?,?,'COMPLETED')", orderId, memberId, "REVIEW" + orderId);
        jdbcTemplate.update("INSERT INTO shiwu_order_item(id,order_id,product_id,name,sku_name) VALUES(?,?,?,?,?)", first, orderId, productId, "下单商品快照", "颜色：红色");
        jdbcTemplate.update("INSERT INTO shiwu_order_item(id,order_id,product_id,name,sku_name) VALUES(?,?,?,?,?)", second, orderId, productId, "下单商品快照", "颜色：蓝色");
        return new Fixture(memberId, productId, orderId, first, second);
    }

    private void authenticate(String... permissions) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test-admin", "unused",
                List.of(permissions).stream().map(SimpleGrantedAuthority::new).toList()));
    }

    private void assertCode(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private record Fixture(String memberId, String productId, String orderId, String firstItem, String secondItem) {
    }
}
