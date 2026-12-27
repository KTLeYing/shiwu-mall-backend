package com.shiwu.mall.member;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.controller.admin.AdminMemberController;
import com.shiwu.mall.member.dto.request.MemberOrderQueryRequest;
import com.shiwu.mall.member.dto.request.MemberQueryRequest;
import com.shiwu.mall.member.dto.request.MemberStatusRequest;
import com.shiwu.mall.member.dto.vo.MemberManagementVO;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.service.MemberAccountService;
import com.shiwu.mall.member.service.MemberManagementService;
import com.shiwu.mall.report.controller.admin.AdminReportController;
import com.shiwu.mall.report.dto.vo.DashboardVO;
import com.shiwu.mall.report.service.ReportService;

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
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正式 Mapper 和事务验证统计口径、会员隔离、并发启停及权限
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.order.close-job-enabled=false",
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/cart_address_schema.sql,classpath:db/trade_schema.sql,classpath:db/payment_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql,classpath:db/operations_init.sql"
})
class OperationsIntegrationTests {

    @Autowired
    private ReportService reportService;

    @Autowired
    private MemberManagementService memberManagementService;

    @Autowired
    private MemberAccountService memberAccountService;

    @Autowired
    private AdminMemberController adminMemberController;

    @Autowired
    private AdminReportController adminReportController;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 仅用于写入独立测试夹具和验证数据库最终状态
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 每个测试后清除当前线程认证，避免权限上下文泄漏
     */
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 多明细和多次支付记录不放大订单收入，支付按支付日而非创建日统计
     */
    @Test
    void dashboardUsesPaidTimeAndDoesNotMultiplyOrderAmount() {
        DashboardVO baseline = reportService.dashboard(7);
        LocalDateTime start = todayStart();
        String memberId = member("report_" + id(), 1, start);
        String paidOrder = order(memberId, "COMPLETED", 1250, start.minusDays(40), start);
        String unpaidOrder = order(memberId, "PENDING_PAYMENT", 9000, start, null);
        order(memberId, "PENDING_SHIPMENT", 500, start.plusDays(1), start.plusDays(1));
        String productId = id();
        item(paidOrder, productId, 2, 700);
        item(paidOrder, productId, 1, 550);
        item(unpaidOrder, productId, 99, 9000);
        jdbcTemplate.update("INSERT INTO shiwu_payment_record (id,order_id,member_id,amount,status) VALUES (?,?,?,?,?)",
                id(), paidOrder, memberId, 1250, "FAILED");
        jdbcTemplate.update("INSERT INTO shiwu_payment_record (id,order_id,member_id,amount,status) VALUES (?,?,?,?,?)",
                id(), paidOrder, memberId, 1250, "SUCCESS");

        DashboardVO dashboardVO = reportService.dashboard(7);
        assertThat(dashboardVO.getOrderCount()).isEqualTo(baseline.getOrderCount() + 3);
        assertThat(dashboardVO.getPaidAmount()).isEqualTo(baseline.getPaidAmount() + 1750);
        assertThat(dashboardVO.getPendingShipmentCount()).isEqualTo(baseline.getPendingShipmentCount() + 1);
        assertThat(dashboardVO.getMemberCount()).isEqualTo(baseline.getMemberCount() + 1);
        assertThat(dashboardVO.getTodayMemberCount()).isEqualTo(baseline.getTodayMemberCount() + 1);
        assertThat(dashboardVO.getRefundAmount()).isZero();
        assertThat(dashboardVO.getNetPaidAmount()).isEqualTo(dashboardVO.getPaidAmount());
        assertThat(dashboardVO.isDemo()).isTrue();
        assertThat(dashboardVO.getTrend()).hasSize(7);
        var today = dashboardVO.getTrend().get(6);
        var originalToday = baseline.getTrend().get(6);
        assertThat(today.getOrderCount()).isEqualTo(originalToday.getOrderCount() + 1);
        assertThat(today.getPaidAmount()).isEqualTo(originalToday.getPaidAmount() + 1250);
        assertThat(dashboardVO.getHotProducts()).filteredOn(product -> productId.equals(product.getProductId()))
                .singleElement().satisfies(product -> {
                    assertThat(product.getQuantity()).isEqualTo(3);
                    assertThat(product.getAmount()).isEqualTo(1250);
                });
        assertThat(reportService.dashboard(30).getTrend()).hasSize(30);
        assertThatThrownBy(() -> reportService.dashboard(8)).isInstanceOf(BusinessException.class);
    }

    /**
     * UTC 十六点属于下一个北京自然日，日期左闭右开且无数据日补零
     */
    @Test
    void beijingBoundaryAndMissingDaysAreExact() {
        DashboardVO baseline = reportService.dashboard(7);
        LocalDateTime start = todayStart();
        String memberId = member("boundary_" + id(), 1, start.minusSeconds(1));
        order(memberId, "COMPLETED", 100, start.minusSeconds(1), start.minusSeconds(1));
        order(memberId, "COMPLETED", 200, start, start);
        order(memberId, "COMPLETED", 400, start.plusDays(1), start.plusDays(1));
        DashboardVO dashboardVO = reportService.dashboard(7);
        assertThat(dashboardVO.getTodayMemberCount()).isEqualTo(baseline.getTodayMemberCount());
        assertThat(dashboardVO.getTrend().get(5).getPaidAmount()).isEqualTo(baseline.getTrend().get(5).getPaidAmount() + 100);
        assertThat(dashboardVO.getTrend().get(6).getPaidAmount()).isEqualTo(baseline.getTrend().get(6).getPaidAmount() + 200);
        assertThat(dashboardVO.getTrend().get(0).getPaidAmount()).isEqualTo(baseline.getTrend().get(0).getPaidAmount());
        assertThat(dashboardVO.getTrend().get(0).getOrderCount()).isEqualTo(baseline.getTrend().get(0).getOrderCount());
        assertThat(dashboardVO.getTrend()).extracting(day -> day.getDate()).doesNotHaveDuplicates();
    }

    /**
     * 字面量关键词、状态、稳定分页和最小响应字段正确，固定会员不能访问其他订单
     */
    @Test
    void memberPagingStatisticsAndFixedOrderOwnership() throws Exception {
        String marker = "p_%_" + id();
        LocalDateTime time = todayStart();
        String memberId = member(marker, 1, time);
        member(marker + "_off", 0, time.plusSeconds(1));
        String otherMember = member("other_" + id(), 1, time);
        String paidId = order(memberId, "COMPLETED", 333, time, time);
        order(memberId, "PENDING_PAYMENT", 777, time, null);
        order(otherMember, "COMPLETED", 999, time, time);
        item(paidId, id(), 3, 333);
        MemberQueryRequest query = new MemberQueryRequest();
        query.setKeyword("  " + marker + "  ");
        query.setPageSize(1);
        assertThat(memberManagementService.page(query).getTotal()).isEqualTo(2);
        query.setStatus(1);
        var pageVO = memberManagementService.page(query);
        assertThat(pageVO.getTotal()).isEqualTo(1);
        assertThat(pageVO.getRecords()).singleElement().satisfies(member -> {
            assertThat(member.getId()).isEqualTo(memberId);
            assertThat(member.getStatusDesc()).isEqualTo("启用");
            assertThat(member.getOrderCount()).isEqualTo(2);
            assertThat(member.getPaidAmount()).isEqualTo(333);
            assertThat(member.getCreateTime()).isEqualTo(time);
        });
        MemberManagementVO memberVO = memberManagementService.detail(memberId);
        String json = objectMapper.writeValueAsString(memberVO);
        assertThat(json).doesNotContain("password", "authVersion", "auth_version");
        query.setPage(2);
        assertThat(memberManagementService.page(query).getRecords()).isEmpty();
        query.setPageSize(101);
        assertCode(() -> memberManagementService.page(query), MemberErrorCode.INVALID_REQUEST);
        assertCode(() -> memberManagementService.detail("9999999999999999999"), MemberErrorCode.INVALID_REQUEST);
        assertCode(() -> memberManagementService.detail(id()), MemberErrorCode.MEMBER_NOT_FOUND);
        assertThat(memberManagementService.orders(memberId, new MemberOrderQueryRequest()).getRecords())
                .hasSize(2).allSatisfy(order -> assertThat(order.getMemberId()).isEqualTo(memberId));
    }

    /**
     * 并发重复禁用只递增一次版本，启用后旧版本仍失效，新版本通过检查
     */
    @Test
    void concurrentStatusIsIdempotentAndInvalidatesOldSessions() throws Exception {
        String memberId = member("status_" + id(), 1, todayStart());
        SessionPrincipal oldPrincipal = new SessionPrincipal();
        oldPrincipal.setId(memberId);
        oldPrincipal.setAuthVersion(0L);
        assertThat(memberAccountService.isCurrent(oldPrincipal)).isTrue();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> disableAfter(start, memberId));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> disableAfter(start, memberId));
        start.countDown();
        first.get(20, TimeUnit.SECONDS);
        second.get(20, TimeUnit.SECONDS);
        assertThat(version(memberId)).isEqualTo(1);
        assertThat(memberAccountService.isCurrent(oldPrincipal)).isFalse();
        memberManagementService.changeStatus(status(memberId, 1), "test-admin");
        assertThat(version(memberId)).isEqualTo(2);
        assertThat(memberAccountService.isCurrent(oldPrincipal)).isFalse();
        oldPrincipal.setAuthVersion(2L);
        assertThat(memberAccountService.isCurrent(oldPrincipal)).isTrue();
        memberManagementService.changeStatus(status(memberId, 1), "another-admin");
        assertThat(version(memberId)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT update_by FROM shiwu_member_user WHERE id=?", String.class, memberId)).isEqualTo("test-admin");
        assertCode(() -> memberManagementService.changeStatus(status(memberId, 2), "test-admin"), MemberErrorCode.INVALID_REQUEST);
        assertCode(() -> memberManagementService.changeStatus(status(id(), 0), "test-admin"), MemberErrorCode.MEMBER_NOT_FOUND);
    }

    /**
     * 会员读、启停及关联订单权限独立，关联订单必须同时具备两项权限
     */
    @Test
    void controllerPermissionsAreIndependentAndOrdersRequireBoth() {
        String memberId = member("permission_" + id(), 1, todayStart());
        MockHttpServletRequest request = new MockHttpServletRequest();
        authenticate("member:read");
        assertThat(adminMemberController.detail(memberId, request).getCode()).isZero();
        assertThatThrownBy(() -> adminMemberController.orders(memberId, new MemberOrderQueryRequest(), request)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminMemberController.changeStatus(status(memberId, 0), new SessionPrincipal(), request)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminReportController.dashboard("7", request)).isInstanceOf(AccessDeniedException.class);
        authenticate("order:read");
        assertThatThrownBy(() -> adminMemberController.orders(memberId, new MemberOrderQueryRequest(), request)).isInstanceOf(AccessDeniedException.class);
        authenticate("member:read", "order:read");
        assertThat(adminMemberController.orders(memberId, new MemberOrderQueryRequest(), request).getCode()).isZero();
        authenticate("member:status");
        SessionPrincipal operator = new SessionPrincipal();
        operator.setId("test-admin");
        assertThat(adminMemberController.changeStatus(status(memberId, 0), operator, request).getCode()).isZero();
        assertThatThrownBy(() -> adminMemberController.detail(memberId, request)).isInstanceOf(AccessDeniedException.class);
        authenticate("workbench:read");
        assertThat(adminReportController.dashboard("7", request).getCode()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_menu m JOIN shiwu_admin_menu p ON p.id=m.parent_id WHERE m.route_name='members' AND p.route_name='member-group'", Long.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shiwu_admin_role_permission WHERE role_id=3 AND permission_id IN (6401,6402)", Long.class)).isEqualTo(2);
    }

    private void authenticate(String... permissions) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "test-admin", "unused", Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }

    private void disableAfter(CountDownLatch start, String memberId) {
        try {
            start.await();
            memberManagementService.changeStatus(status(memberId, 0), "test-admin");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private MemberStatusRequest status(String id, int value) {
        MemberStatusRequest input = new MemberStatusRequest();
        input.setId(id);
        input.setStatus(value);
        return input;
    }

    private long version(String memberId) {
        return jdbcTemplate.queryForObject("SELECT auth_version FROM shiwu_member_user WHERE id=?", Long.class, memberId);
    }

    private String member(String username, int status, LocalDateTime time) {
        String memberId = id();
        jdbcTemplate.update("INSERT INTO shiwu_member_user (id,username,nickname,status,auth_version,create_time,update_time) VALUES (?,?,?,?,0,?,?)",
                memberId, username, username, status, time, time);
        return memberId;
    }

    private String order(String memberId, String status, long amount, LocalDateTime created, LocalDateTime paid) {
        String orderId = id();
        jdbcTemplate.update("INSERT INTO shiwu_order_info (id,order_no,member_id,request_key,status,pay_amount,create_time,paid_time) VALUES (?,?,?,?,?,?,?,?)",
                orderId, "SW" + orderId, memberId, orderId, status, amount, created, paid);
        return orderId;
    }

    private void item(String orderId, String productId, int quantity, long amount) {
        jdbcTemplate.update("INSERT INTO shiwu_order_item (id,order_id,product_id,name,quantity,amount) VALUES (?,?,?,?,?,?)",
                id(), orderId, productId, "历史商品", quantity, amount);
    }

    private LocalDateTime todayStart() {
        return LocalDate.now(ZoneId.of("Asia/Shanghai")).atStartOfDay(ZoneId.of("Asia/Shanghai"))
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private void assertCode(Runnable action, MemberErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(expected));
    }

    private String id() {
        return Long.toString(IdGenerator.nextId());
    }
}
