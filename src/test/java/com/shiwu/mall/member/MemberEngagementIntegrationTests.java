package com.shiwu.mall.member;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberEngagementQueryRequest;
import com.shiwu.mall.member.dto.request.MemberFavoriteRequest;
import com.shiwu.mall.member.dto.vo.MemberEngagementVO;
import com.shiwu.mall.member.exception.MemberEngagementErrorCode;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.member.service.MemberEngagementService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用正式 Mapper 和事务验证收藏重放上限归属浏览裁剪及共享会员锁
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/member_engagement_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class MemberEngagementIntegrationTests {

    @Autowired
    private MemberEngagementService memberEngagementService;

    @Autowired
    private MemberResourceMapper memberResourceMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    /**
     * 仅用于创建独立夹具和验证数据库最终状态
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 设置目标状态可重放且状态查询和取消严格按会员隔离
     */
    @Test
    void favoriteTargetStateIsIdempotentAndMemberScoped() {
        String owner = member();
        String other = member();
        String productId = product();
        favorite(owner, productId, true);
        LocalDateTime created = page(owner, false).get(0).getCreateTime();
        favorite(owner, productId, true);
        assertThat(page(owner, false)).hasSize(1);
        assertThat(page(owner, false).get(0).getCreateTime()).isEqualTo(created);
        assertThat(memberEngagementService.state(owner, productId).getFavorited()).isTrue();
        assertThat(memberEngagementService.state(other, productId).getFavorited()).isFalse();
        favorite(other, productId, false);
        assertThat(page(owner, false)).hasSize(1);
        favorite(owner, productId, false);
        favorite(owner, productId, false);
        assertThat(page(owner, false)).isEmpty();
    }

    /**
     * 五百件上限仍允许已有收藏重放和取消，失败不落库
     */
    @Test
    void favoriteLimitAllowsReplayAndRemovalWithoutCreatingOverflow() {
        String memberId = member();
        String productId = product();
        favorite(memberId, productId, true);
        for (int index = 1; index < 500; index++) {
            jdbcTemplate.update("INSERT INTO shiwu_member_favorite(id,member_id,product_id,product_name) VALUES(?,?,?,?)",
                    id(), memberId, id(), "历史收藏");
        }
        favorite(memberId, productId, true);
        assertCode(() -> favorite(memberId, product(), true), MemberEngagementErrorCode.FAVORITE_LIMIT);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_member_favorite WHERE member_id=?", Long.class, memberId)).isEqualTo(500L);
        favorite(memberId, productId, false);
        favorite(memberId, product(), true);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_member_favorite WHERE member_id=?", Long.class, memberId)).isEqualTo(500L);
    }

    /**
     * 两个并发首次收藏和两个并发新增在上限边界不会重复或超量
     */
    @Test
    void concurrentFavoritesSerializeDuplicatesAndLimitBoundary() throws Exception {
        String memberId = member();
        String productId = product();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> afterFavorite(start, memberId, productId));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> afterFavorite(start, memberId, productId));
        start.countDown();
        assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS))).containsOnly(0);
        assertThat(page(memberId, false)).hasSize(1);
        for (int index = 1; index < 499; index++) {
            jdbcTemplate.update("INSERT INTO shiwu_member_favorite(id,member_id,product_id) VALUES(?,?,?)", id(), memberId, id());
        }
        String next = product();
        String last = product();
        CountDownLatch limitStart = new CountDownLatch(1);
        CompletableFuture<Integer> third = CompletableFuture.supplyAsync(() -> afterFavorite(limitStart, memberId, next));
        CompletableFuture<Integer> fourth = CompletableFuture.supplyAsync(() -> afterFavorite(limitStart, memberId, last));
        limitStart.countDown();
        assertThat(List.of(third.get(10, TimeUnit.SECONDS), fourth.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(0, 41002);
    }

    /**
     * 有效商品读取当前名称价格且零库存仍有效，下架删除后保留快照并隐藏无授权图片
     */
    @Test
    void liveGoodsUseCurrentValuesAndInvalidGoodsKeepSafeSnapshots() {
        String memberId = member();
        String productId = product();
        String imageId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_image(id,content_type,content) VALUES(?,'image/png',?)", imageId, new byte[] {1});
        jdbcTemplate.update("INSERT INTO shiwu_product_gallery(id,product_id,image_id,sort_order) VALUES(?,?,?,0)", id(), productId, imageId);
        favorite(memberId, productId, true);
        memberEngagementService.visit(memberId, productId);
        jdbcTemplate.update("UPDATE shiwu_product_item SET name='当前名称' WHERE id=?", productId);
        jdbcTemplate.update("UPDATE shiwu_product_sku SET price=2250,stock=0 WHERE product_id=?", productId);
        MemberEngagementVO current = page(memberId, false).get(0);
        assertThat(current.getName()).isEqualTo("当前名称");
        assertThat(current.getPrice()).isEqualTo(2250);
        assertThat(current.getValid()).isTrue();
        assertThat(current.getCoverUrl()).isEqualTo("/api/h5/product/image/" + imageId);
        assertThat(current.getVisitedTime()).isNull();
        assertThat(current.getCreateTime()).isNotNull();
        assertThat(current.getUpdateTime()).isNotNull();
        jdbcTemplate.update("UPDATE shiwu_product_item SET status='OFF_SALE' WHERE id=?", productId);
        MemberEngagementVO invalid = page(memberId, true).get(0);
        assertThat(invalid.getName()).isEqualTo("快照商品");
        assertThat(invalid.getPrice()).isZero();
        assertThat(invalid.getCoverUrl()).isEmpty();
        assertThat(invalid.getValid()).isFalse();
        assertThat(invalid.getInvalidReason()).isNotBlank();
        assertThat(invalid.getVisitedTime()).isNotNull();
        assertCode(() -> memberEngagementService.visit(memberId, productId), MemberEngagementErrorCode.PRODUCT_UNAVAILABLE);
        favorite(memberId, productId, true);
        jdbcTemplate.update("DELETE FROM shiwu_product_item WHERE id=?", productId);
        assertThat(page(memberId, false).get(0).getName()).isEqualTo("快照商品");
        favorite(memberId, productId, false);
    }

    /**
     * 分类链禁用使商品失效并拒绝新收藏，缺失商品和无效参数不写记录
     */
    @Test
    void unavailableProductsAndInvalidRequestsFailWithoutMutation() {
        String memberId = member();
        String productId = product();
        jdbcTemplate.update("UPDATE shiwu_product_category SET status=0 WHERE id=(SELECT category_id FROM shiwu_product_item WHERE id=?)", productId);
        assertCode(() -> favorite(memberId, productId, true), MemberEngagementErrorCode.PRODUCT_UNAVAILABLE);
        assertCode(() -> memberEngagementService.visit(memberId, id()), MemberEngagementErrorCode.PRODUCT_UNAVAILABLE);
        assertCode(() -> memberEngagementService.visit(memberId, "9223372036854775808"), MemberEngagementErrorCode.INVALID_REQUEST);
        assertCode(() -> memberEngagementService.visit("0", productId), MemberEngagementErrorCode.MEMBER_NOT_FOUND);
        MemberFavoriteRequest input = new MemberFavoriteRequest();
        input.setProductId(productId);
        assertCode(() -> memberEngagementService.favorite(memberId, input), MemberEngagementErrorCode.INVALID_REQUEST);
        MemberEngagementQueryRequest query = new MemberEngagementQueryRequest();
        query.setPageSize(101);
        assertCode(() -> memberEngagementService.page(memberId, query, false), MemberEngagementErrorCode.INVALID_REQUEST);
        assertThat(page(memberId, false)).isEmpty();
        assertThat(page(memberId, true)).isEmpty();
    }

    /**
     * 浏览按访问时间与标识稳定倒序并裁剪最老记录，重访不重复且保留创建时间
     */
    @Test
    void historyRetainsLatestHundredWithStableTiesAndRefreshesExisting() {
        String memberId = member();
        String revisited = product();
        memberEngagementService.visit(memberId, revisited);
        LocalDateTime created = page(memberId, true).get(0).getCreateTime();
        jdbcTemplate.update("UPDATE shiwu_member_browse SET visited_time='2000-01-01 00:00:00' WHERE member_id=?", memberId);
        for (int index = 0; index < 100; index++) {
            jdbcTemplate.update("INSERT INTO shiwu_member_browse(id,member_id,product_id,product_name,visited_time) VALUES(?,?,?,?,'2001-01-01 00:00:00')",
                    id(), memberId, id(), "旧记录");
        }
        memberEngagementService.visit(memberId, revisited);
        List<MemberEngagementVO> items = page(memberId, true);
        assertThat(items).hasSize(100);
        assertThat(items.get(0).getProductId()).isEqualTo(revisited);
        assertThat(items.get(0).getCreateTime()).isEqualTo(created);
        List<Long> retainedIds = jdbcTemplate.queryForList("SELECT id FROM shiwu_member_browse WHERE member_id=? ORDER BY visited_time DESC,id DESC", Long.class, memberId);
        assertThat(retainedIds.subList(1, retainedIds.size())).isSortedAccordingTo((left, right) -> Long.compare(right, left));
        String newest = product();
        memberEngagementService.visit(memberId, newest);
        assertThat(page(memberId, true)).hasSize(100);
        assertThat(page(memberId, true).get(0).getProductId()).isEqualTo(newest);
    }

    /**
     * 移除和清空幂等且不能影响其他会员，收藏不随清空浏览删除
     */
    @Test
    void historyRemovalAndClearAreIdempotentAndMemberScoped() {
        String owner = member();
        String other = member();
        String productId = product();
        memberEngagementService.visit(owner, productId);
        memberEngagementService.visit(other, productId);
        favorite(owner, productId, true);
        memberEngagementService.removeHistory(other, productId);
        memberEngagementService.removeHistory(other, productId);
        assertThat(page(owner, true)).hasSize(1);
        memberEngagementService.clearHistory(other);
        memberEngagementService.clearHistory(owner);
        memberEngagementService.clearHistory(owner);
        assertThat(page(owner, true)).isEmpty();
        assertThat(page(owner, false)).hasSize(1);
    }

    /**
     * 持有父会员锁时所有四种写操作等待提交，证明跨实例共享锁覆盖清空与删除
     */
    @Test
    void allWritesWaitForSharedMemberParentLock() throws Exception {
        String memberId = member();
        String productId = product();
        List<Runnable> actions = List.of(() -> favorite(memberId, productId, true),
                () -> memberEngagementService.visit(memberId, productId),
                () -> memberEngagementService.removeHistory(memberId, productId),
                () -> memberEngagementService.clearHistory(memberId));
        for (Runnable action : actions) {
            CountDownLatch acquired = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
                memberResourceMapper.lockMember(memberId);
                acquired.countDown();
                await(release);
            }));
            assertThat(acquired.await(5, TimeUnit.SECONDS)).isTrue();
            CountDownLatch started = new CountDownLatch(1);
            CompletableFuture<Void> writer = CompletableFuture.runAsync(() -> {
                started.countDown();
                action.run();
            });
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> writer.get(150, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            } finally {
                release.countDown();
            }
            holder.get(5, TimeUnit.SECONDS);
            writer.get(5, TimeUnit.SECONDS);
        }
    }

    /**
     * 收藏和浏览分页返回总数及默认页容量，空历史时间不会伪造
     */
    @Test
    void paginationPreservesTotalAndNullableHistoricalTimes() {
        String memberId = member();
        for (int index = 0; index < 12; index++) {
            jdbcTemplate.update("INSERT INTO shiwu_member_favorite(id,member_id,product_id,product_name,create_time,update_time) VALUES(?,?,?,?,NULL,NULL)",
                    id(), memberId, id(), "历史商品");
        }
        MemberEngagementQueryRequest query = new MemberEngagementQueryRequest();
        assertThat(memberEngagementService.page(memberId, query, false).getRecords()).hasSize(10);
        query.setPage(2);
        var pageVO = memberEngagementService.page(memberId, query, false);
        assertThat(pageVO.getTotal()).isEqualTo(12);
        assertThat(pageVO.getPage()).isEqualTo(2);
        assertThat(pageVO.getPageSize()).isEqualTo(10);
        assertThat(pageVO.getRecords()).hasSize(2);
        assertThat(pageVO.getRecords().get(0).getCreateTime()).isNull();
        assertThat(pageVO.getRecords().get(0).getUpdateTime()).isNull();
    }

    private List<MemberEngagementVO> page(String memberId, boolean history) {
        MemberEngagementQueryRequest query = new MemberEngagementQueryRequest();
        query.setPageSize(100);
        return memberEngagementService.page(memberId, query, history).getRecords();
    }

    private String member() {
        String memberId = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username) VALUES(?,?)", memberId, "engagement_" + memberId);
        return memberId;
    }

    private String product() {
        String categoryId = id();
        String productId = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", categoryId, categoryId);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,'ON_SALE')", productId, categoryId, "快照商品");
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,1299,0)", id(), productId);
        return productId;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private void favorite(String memberId, String productId, boolean favorited) {
        MemberFavoriteRequest input = new MemberFavoriteRequest();
        input.setProductId(productId);
        input.setFavorited(favorited);
        memberEngagementService.favorite(memberId, input);
    }

    private int afterFavorite(CountDownLatch start, String memberId, String productId) {
        await(start);
        try {
            favorite(memberId, productId, true);
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待会员锁测试超时");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void assertCode(Runnable action, MemberEngagementErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
