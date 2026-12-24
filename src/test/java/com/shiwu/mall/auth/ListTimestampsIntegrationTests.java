package com.shiwu.mall.auth;

import java.time.LocalDateTime;
import java.util.List;

import com.shiwu.mall.admin.audit.service.AdminAuditLogService;
import com.shiwu.mall.admin.dto.request.AuditQueryRequest;
import com.shiwu.mall.admin.service.AdminManagementService;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.security.SessionPrincipal;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.product.dto.request.CategorySaveRequest;
import com.shiwu.mall.product.dto.request.ProductQueryRequest;
import com.shiwu.mall.product.service.ProductService;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证八类后台列表读取真实持久化时间，以及编辑后时间的变化
 */
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
@Transactional
class ListTimestampsIntegrationTests {

    private static final LocalDateTime CREATED = LocalDateTime.of(2020, 3, 4, 5, 6, 7);

    private static final LocalDateTime UPDATED = LocalDateTime.of(2021, 4, 5, 6, 7, 8);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SqlSessionTemplate sqlSessionTemplate;

    @Autowired
    private AdminManagementService adminManagementService;

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Autowired
    private AdminAuditLogService adminAuditLogService;

    @Autowired
    private ProductService productService;

    /**
     * 用不同的创建和更新时间验证 SQL、结果映射和 VO 转换，避免只显示占位符
     */
    @Test
    void allManagementListsReturnPersistedTimestamps() {
        String id = Long.toString(IdGenerator.nextId());
        String name = "timestamp_" + id;
        jdbcTemplate.update("INSERT INTO shiwu_admin_user(id,username,create_time,update_time) VALUES(?,?,?,?)", id, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_admin_role(id,code,name,create_time,update_time) VALUES(?,?,?,?,?)", id, name, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_admin_permission(id,code,name,create_time,update_time) VALUES(?,?,?,?,?)", id, name, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_admin_menu(id,name,route_name,create_time,update_time) VALUES(?,?,?,?,?)", id, name, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_admin_audit_log(id,operator_username,create_time,update_time) VALUES(?,?,?,?)", id, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,create_time,update_time) VALUES(?,?,?,?)", id, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_product_item(id,category_id,name,create_time,update_time) VALUES(?,?,?,?,?)", id, id, name, CREATED, UPDATED);
        jdbcTemplate.update("INSERT INTO shiwu_product_sku(id,product_id,price,stock) VALUES(?,?,100,1)", id, id);
        jdbcTemplate.update("INSERT INTO shiwu_product_banner(id,title,create_time,update_time) VALUES(?,?,?,?)", id, name, CREATED, UPDATED);

        var accountVO = adminManagementService.page(1, 100).getRecords().stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(accountVO.getCreateTime(), accountVO.getUpdateTime());
        var roleVO = adminPermissionService.list(principal()).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(roleVO.getCreateTime(), roleVO.getUpdateTime());
        var permissionVO = adminPermissionService.permissions(principal()).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(permissionVO.getCreateTime(), permissionVO.getUpdateTime());
        var menuVO = adminPermissionService.adminMenus(principal()).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(menuVO.getCreateTime(), menuVO.getUpdateTime());
        AuditQueryRequest auditQueryRequest = new AuditQueryRequest();
        auditQueryRequest.setOperatorUsername(name);
        var auditLogVO = adminAuditLogService.page(auditQueryRequest, principal()).getRecords().get(0);
        assertTimes(auditLogVO.getCreateTime(), auditLogVO.getUpdateTime());
        var categoryVO = productService.categories(false).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(categoryVO.getCreateTime(), categoryVO.getUpdateTime());
        ProductQueryRequest productQueryRequest = new ProductQueryRequest();
        productQueryRequest.setKeyword(name);
        var productVO = productService.page(productQueryRequest, false).getRecords().get(0);
        assertTimes(productVO.getCreateTime(), productVO.getUpdateTime());
        var bannerVO = productService.banners(false).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertTimes(bannerVO.getCreateTime(), bannerVO.getUpdateTime());
    }

    /**
     * 编辑保留原创建时间并刷新更新时间，历史空时间仍能正常查询
     */
    @Test
    void editingPreservesCreationTimeAndRefreshesUpdateTime() {
        String id = Long.toString(IdGenerator.nextId());
        jdbcTemplate.update("INSERT INTO shiwu_product_category(id,name,create_time,update_time) VALUES(?,?,?,?)", id, "time_" + id, CREATED, UPDATED);
        CategorySaveRequest request = new CategorySaveRequest();
        request.setId(id);
        request.setName("updated_" + id);
        productService.saveCategory(request, "test");
        var categoryVO = productService.categories(false).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertThat(categoryVO.getCreateTime()).isEqualTo(CREATED);
        assertThat(categoryVO.getUpdateTime()).isAfter(UPDATED);
        jdbcTemplate.update("UPDATE shiwu_product_category SET create_time=NULL,update_time=NULL WHERE id=?", id);
        // 测试直接修改夹具后清理一级缓存，模拟下一次独立 HTTP 查询
        sqlSessionTemplate.clearCache();
        var legacyVO = productService.categories(false).stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
        assertThat(legacyVO.getCreateTime()).isNull();
        assertThat(legacyVO.getUpdateTime()).isNull();
    }

    /**
     * 断言数据库中的两个时间独立且准确返回
     */
    private void assertTimes(LocalDateTime createTime, LocalDateTime updateTime) {
        assertThat(createTime).isEqualTo(CREATED);
        assertThat(updateTime).isEqualTo(UPDATED);
    }

    /**
     * 创建仅用于读取管理数据的超级管理员身份
     */
    private SessionPrincipal principal() {
        SessionPrincipal principal = new SessionPrincipal();
        principal.setId("1");
        principal.setRoleCodes(List.of("SUPER_ADMIN"));
        return principal;
    }
}
