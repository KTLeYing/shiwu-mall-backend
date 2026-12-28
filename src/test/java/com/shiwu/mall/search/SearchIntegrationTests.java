package com.shiwu.mall.search;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.search.dto.request.SearchHotSaveRequest;
import com.shiwu.mall.search.dto.request.SearchHotDeleteRequest;
import com.shiwu.mall.search.exception.SearchErrorCode;
import com.shiwu.mall.search.service.AdminSearchService;
import com.shiwu.mall.search.service.SearchService;
import com.shiwu.mall.search.service.SearchValidation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正式 Mapper 与事务验证搜索可见性、历史隔离及热词并发约束
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/search_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/search_init.sql"
})
class SearchIntegrationTests {

    @Autowired
    private SearchService searchService;
    @Autowired
    private AdminSearchService adminSearchService;
    @Autowired
    private MemberResourceMapper memberResourceMapper;
    @Autowired
    private TransactionTemplate transactionTemplate;
    /**
     * 仅构造独立夹具并断言数据库状态
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 大小写空白去重、稳定十条裁剪与会员隔离
     */
    @Test
    void historyNormalizesDeduplicatesTrimsAndScopes() {
        String owner = member();
        String other = member();
        searchService.saveHistory(owner, "  HELLO\t World  ");
        String firstId = searchService.history(owner).get(0).getId();
        searchService.saveHistory(owner, "hello world");
        assertThat(searchService.history(owner)).hasSize(1);
        assertThat(searchService.history(owner).get(0).getId()).isEqualTo(firstId);
        assertThat(searchService.history(owner).get(0).getKeyword()).isEqualTo("hello world");
        searchService.removeHistory(other, firstId);
        assertThat(searchService.history(owner)).hasSize(1);
        assertThat(searchService.history(other)).isEmpty();
        for (int index = 0; index < 15; index++) {
            searchService.saveHistory(owner, "词" + index);
        }
        assertThat(searchService.history(owner)).hasSize(10);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_search_history WHERE member_id=?", Integer.class, owner)).isEqualTo(10);
        searchService.clearHistory(owner);
        assertThat(searchService.history(owner)).isEmpty();
        assertThat(SearchValidation.keyword("😀".repeat(64), false)).hasSize(128);
        assertCode(() -> searchService.saveHistory(owner, "😀".repeat(65)), SearchErrorCode.INVALID_REQUEST);
    }

    /**
     * 并发去重且清空持锁期间新增必须等待，再按提交顺序落库
     */
    @Test
    void concurrentHistoryWritesAndClearShareMemberParentLock() throws Exception {
        String member = member();
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> searchService.saveHistory(member, "same"));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> searchService.saveHistory(member, "SAME"));
        CompletableFuture.allOf(first, second).get(10, TimeUnit.SECONDS);
        assertThat(searchService.history(member)).hasSize(1);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> clearing = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
            memberResourceMapper.lockMember(member);
            searchService.clearHistory(member);
            locked.countDown();
            await(release);
        }));
        assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> saving = CompletableFuture.runAsync(() -> searchService.saveHistory(member, "after-clear"));
        assertThatThrownBy(() -> saving.get(150, TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);
        release.countDown();
        CompletableFuture.allOf(clearing, saving).get(10, TimeUnit.SECONDS);
        assertThat(searchService.history(member)).extracting(item -> item.getKeyword()).containsExactly("after-clear");
    }

    /**
     * LIKE 特殊字符仅按字面匹配，下架及隐藏父分类和停用SKU均不可见
     */
    @Test
    void suggestionsEscapeWildcardsAndRespectFullVisibility() {
        String token = id();
        String parent = id();
        String category = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,status) VALUES(?,?,1)", parent, parent);
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,parent_id,name,status) VALUES(?,?,?,1)", category, parent, category);
        String visible = product(category, token + "%_!", "ON_SALE", 1);
        product(category, token + "anything", "ON_SALE", 1);
        product(category, token + "%_!", "OFF_SALE", 1);
        product(category, token + "%_!", "ON_SALE", 0);
        assertThat(searchService.suggest(token + "%_!")).extracting(item -> item.getProductId()).containsExactly(visible);
        jdbcTemplate.update("UPDATE shiwu_product_category SET status=0 WHERE id=?", parent);
        assertThat(searchService.suggest(token)).isEmpty();
        assertThat(searchService.suggest(" ")).isEmpty();
    }

    /**
     * 热词唯一冲突、旧版本、十条公开上限及并发总量上限
     */
    @Test
    void hotWordsEnforceUniquenessVersionAndConcurrentTotalLimit() throws Exception {
        authorize();
        try {
            String token = id();
            SearchHotSaveRequest input = hot(token);
            String hotId = adminSearchService.save(input, "1");
            assertCode(() -> adminSearchService.save(hot(" " + token + " "), "1"), SearchErrorCode.KEYWORD_EXISTS);
            input.setId(hotId);
            input.setVersion(0);
            adminSearchService.save(input, "1");
            assertCode(() -> adminSearchService.save(input, "1"), SearchErrorCode.VERSION_CONFLICT);
            SearchHotDeleteRequest deletion = new SearchHotDeleteRequest();
            deletion.setId(hotId);
            deletion.setVersion(0);
            assertCode(() -> adminSearchService.delete(deletion, "1"), SearchErrorCode.VERSION_CONFLICT);
            long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_search_hot_keyword", Long.class);
            for (int index = (int) count; index < 99; index++) {
                jdbcTemplate.update("INSERT INTO shiwu_search_hot_keyword(id,keyword) VALUES(?,?)", id(), id());
            }
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> saveHotCode(id()));
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> saveHotCode(id()));
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(0, 110005);
            assertThat(searchService.hot()).hasSize(10);
            assertThat(adminSearchService.list("", null)).hasSize(100);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private int saveHotCode(String keyword) {
        authorize();
        try {
            adminSearchService.save(hot(keyword), "1");
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authorize() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test", "", List.of(
                new SimpleGrantedAuthority("search:read"), new SimpleGrantedAuthority("search:write"))));
    }

    private SearchHotSaveRequest hot(String keyword) {
        SearchHotSaveRequest input = new SearchHotSaveRequest();
        input.setKeyword(keyword);
        input.setStatus(1);
        input.setSortOrder(0);
        return input;
    }

    private String product(String category, String name, String status, int skuStatus) {
        String product = id();
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,status) VALUES(?,?,?,?)", product, category, name, status);
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,status) VALUES(?,?,?)", id(), product, skuStatus);
        return product;
    }

    private String member() {
        String id = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user(id,username) VALUES(?,?)", id, "search_" + id);
        return id;
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待锁测试超时");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void assertCode(Runnable action, SearchErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
