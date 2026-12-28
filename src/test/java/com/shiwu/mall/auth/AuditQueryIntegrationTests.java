package com.shiwu.mall.auth;

import java.util.List;

import com.shiwu.mall.admin.audit.service.AdminAuditLogService;
import com.shiwu.mall.admin.dto.request.AuditQueryRequest;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证请求路径筛选及会员目录升级后的权限边界
 */
@ActiveProfiles("test")
@SpringBootTest
@Transactional
class AuditQueryIntegrationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminAuditLogService adminAuditLogService;

    @Autowired
    private AdminPermissionService adminPermissionService;

    /**
     * 请求路径与其他条件组合后，分页记录与总数保持一致
     */
    @Test
    void pathCombinesWithExistingFiltersAndPagination() {
        String username = "audit_" + IdGenerator.nextId();
        insert(username, "ADMIN", "CREATE", "/api/admin/permission/save");
        insert(username, "ADMIN", "UPDATE", "/api/admin/permission/save");
        insert(username, "ADMIN", "CREATE", "/api/admin/menu/save");
        insert(username, "PRODUCT", "CREATE", "/api/admin/permission/save");
        AuditQueryRequest request = new AuditQueryRequest();
        request.setOperatorUsername(username);
        request.setModule("ADMIN");
        request.setActions(List.of("CREATE", "UPDATE"));
        request.setUri("  /permission/  ");
        request.setPageSize(1);
        var firstPage = adminAuditLogService.page(request, principal());
        assertThat(firstPage.getTotal()).isEqualTo(2);
        assertThat(firstPage.getRecords()).hasSize(1);
        assertThat(firstPage.getRecords().get(0).getUri()).isEqualTo("/api/admin/permission/save");
        request.setPage(2);
        var secondPage = adminAuditLogService.page(request, principal());
        assertThat(secondPage.getTotal()).isEqualTo(2);
        assertThat(secondPage.getRecords()).hasSize(1);
        assertThat(secondPage.getRecords().get(0).getId()).isNotEqualTo(firstPage.getRecords().get(0).getId());
        request.setUri("/does-not-exist");
        assertThat(adminAuditLogService.page(request, principal()).getTotal()).isZero();
        assertThat(adminAuditLogService.page(request, principal()).getRecords()).isEmpty();
    }

    /**
     * 清空路径恢复全部记录，百分号和下划线按普通字符匹配
     */
    @Test
    void emptyPathsAndLiteralSpecialCharactersAreHandled() {
        String username = "audit_" + IdGenerator.nextId();
        insert(username, "ADMIN", "CREATE", "/api/admin/test_%/save");
        insert(username, "ADMIN", "CREATE", "/api/admin/testABC/save");
        AuditQueryRequest request = new AuditQueryRequest();
        request.setOperatorUsername(username);
        request.setUri("_%");
        var filtered = adminAuditLogService.page(request, principal());
        assertThat(filtered.getTotal()).isEqualTo(1);
        assertThat(filtered.getRecords()).hasSize(1);
        assertThat(filtered.getRecords().get(0).getUri()).contains("_%");
        request.setUri("   ");
        assertThat(adminAuditLogService.page(request, principal()).getTotal()).isEqualTo(2);
        request.setUri(null);
        assertThat(adminAuditLogService.page(request, principal()).getRecords()).hasSize(2);
        SessionPrincipal ordinaryAdmin = new SessionPrincipal();
        ordinaryAdmin.setRoleCodes(List.of("ADMIN"));
        assertThatThrownBy(() -> adminAuditLogService.page(request, ordinaryAdmin))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(AdminErrorCode.SUPER_ADMIN_REQUIRED));
    }

    /**
     * 新环境与重复升级后会员页面只出现在有权限的会员目录下
     */
    @Test
    @Sql(scripts = {"/db/operations_init.sql", "/upgrade/member_menu_grouping.sql", "/upgrade/member_menu_grouping.sql"},
            config = @SqlConfig(encoding = "UTF-8"))
    void memberGroupingIsRepeatableAndPermissionAware() {
        var menus = adminPermissionService.menus(List.of("member:read"));
        assertThat(menus).hasSize(1);
        assertThat(menus.get(0).getName()).isEqualTo("会员模块");
        assertThat(menus.get(0).getRouteName()).isEqualTo("member-group");
        assertThat(menus.get(0).getChildren()).hasSize(1);
        assertThat(menus.get(0).getChildren().get(0).getRouteName()).isEqualTo("members");
        assertThat(menus.get(0).getChildren().get(0).getRoutePath()).isEqualTo("/members");
        assertThat(adminPermissionService.menus(List.of())).isEmpty();
        assertThat(adminPermissionService.menus(List.of("admin:user:read")))
                .noneMatch(menu -> "member-group".equals(menu.getRouteName()));
    }

    /**
     * 创建仅供当前事务查询的审计夹具
     */
    private void insert(String username, String module, String action, String uri) {
        jdbcTemplate.update("INSERT INTO shiwu_admin_audit_log(id,operator_username,module,action,uri) VALUES(?,?,?,?,?)",
                IdGenerator.nextId(), username, module, action, uri);
    }

    /**
     * 创建查询审计所需的超级管理员身份
     */
    private SessionPrincipal principal() {
        SessionPrincipal principal = new SessionPrincipal();
        principal.setId("1");
        principal.setRoleCodes(List.of("SUPER_ADMIN"));
        return principal;
    }
}
