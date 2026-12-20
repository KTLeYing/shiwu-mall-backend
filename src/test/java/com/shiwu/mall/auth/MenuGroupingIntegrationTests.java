package com.shiwu.mall.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.shiwu.mall.admin.dto.request.MenuSaveRequest;
import com.shiwu.mall.admin.dto.vo.MenuVO;
import com.shiwu.mall.admin.enums.AdminMenuTypeEnum;
import com.shiwu.mall.admin.exception.AdminErrorCode;
import com.shiwu.mall.admin.service.AdminPermissionService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.security.SessionPrincipal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证目录菜单维护、按权限构树及多实例并发调整的数据库边界
 */
@ActiveProfiles("test")
@SpringBootTest
class MenuGroupingIntegrationTests {

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdMenuIds = new ArrayList<>();

    /**
     * 只清理当前测试创建的菜单，不影响初始化目录
     */
    @AfterEach
    void cleanupMenus() {
        for (Long menuId : createdMenuIds) {
            jdbcTemplate.update("DELETE FROM shiwu_admin_menu WHERE id=?", menuId);
        }
    }

    /**
     * 初始化目录按真实权限保留可见子菜单，其他模块保持隐藏
     */
    @Test
    void groupedMenusKeepOnlyAuthorizedChildren() {
        List<MenuVO> menus = adminPermissionService.menus(List.of("admin:user:read"));
        assertThat(menus).hasSize(1);
        MenuVO common = menus.get(0);
        assertThat(common.getRouteName()).isEqualTo("common-group");
        assertThat(common.getRoutePath()).isEmpty();
        assertThat(common.getChildren()).extracting(MenuVO::getRouteName).containsExactly("accounts");
        assertThat(adminPermissionService.menus(List.of())).isEmpty();
    }

    /**
     * 目录不需要页面路径，管理列表和枚举能识别目录类型
     */
    @Test
    void directoriesHaveEmptyRoutesAndInheritVisibilityFromChildren() {
        MenuSaveRequest directory = menu(AdminMenuTypeEnum.DIRECTORY, "0");
        directory.setPermissionCode("admin:role:read");
        long parentId = create(directory);
        MenuSaveRequest child = menu(AdminMenuTypeEnum.PAGE, Long.toString(parentId));
        create(child);
        var saved = adminPermissionService.adminMenus(principal()).stream()
                .filter(item -> item.getId().equals(Long.toString(parentId))).findFirst().orElseThrow();
        assertThat(saved.getMenuType()).isEqualTo("DIRECTORY");
        assertThat(saved.getRoutePath()).isEmpty();
        assertThat(saved.getPermissionCode()).isEmpty();
        assertThat(adminPermissionService.menus(List.of("workbench:read"))).extracting(MenuVO::getId)
                .contains(Long.toString(parentId));
        adminPermissionService.changeMenuStatus(Long.toString(parentId), 0, principal());
        assertThat(adminPermissionService.menus(List.of("workbench:read"))).extracting(MenuVO::getId)
                .doesNotContain(Long.toString(parentId));
        assertThat(adminPermissionService.options(principal()).getMenuTypes()).extracting(item -> item.getCode())
                .containsExactly("DIRECTORY", "PAGE");
    }

    /**
     * 禁止循环父链、以页面为父目录和把有子菜单的目录改为页面
     */
    @Test
    void invalidParentAndDirectoryConversionsAreRejected() {
        MenuSaveRequest parent = menu(AdminMenuTypeEnum.DIRECTORY, "0");
        long parentId = create(parent);
        MenuSaveRequest child = menu(AdminMenuTypeEnum.DIRECTORY, Long.toString(parentId));
        long childId = create(child);
        parent.setId(Long.toString(parentId));
        parent.setParentId(Long.toString(childId));
        assertCode(parent, AdminErrorCode.MENU_PARENT_INVALID);
        parent.setParentId("0");
        parent.setMenuType(AdminMenuTypeEnum.PAGE);
        parent.setRoutePath("/menu-test");
        assertCode(parent, AdminErrorCode.MENU_CONFIGURATION_INVALID);
        MenuSaveRequest page = menu(AdminMenuTypeEnum.PAGE, "0");
        long pageId = create(page);
        assertCode(menu(AdminMenuTypeEnum.PAGE, Long.toString(pageId)), AdminErrorCode.MENU_PARENT_INVALID);
        page.setId(Long.toString(pageId));
        page.setRoutePath("");
        assertCode(page, AdminErrorCode.MENU_CONFIGURATION_INVALID);
    }

    /**
     * 两个并发父级调整不会互相形成循环，只有一个调整成功
     */
    @Test
    void concurrentReparentingCannotCreateCycles() throws Exception {
        MenuSaveRequest first = menu(AdminMenuTypeEnum.DIRECTORY, "0");
        MenuSaveRequest second = menu(AdminMenuTypeEnum.DIRECTORY, "0");
        long firstId = create(first);
        long secondId = create(second);
        first.setId(Long.toString(firstId));
        first.setParentId(Long.toString(secondId));
        second.setId(Long.toString(secondId));
        second.setParentId(Long.toString(firstId));
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> saveCode(first));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> saveCode(second));
        assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(0, 30010);
    }

    /**
     * 创建独立菜单输入，页面使用已存在的动作权限
     */
    private MenuSaveRequest menu(AdminMenuTypeEnum type, String parentId) {
        MenuSaveRequest input = new MenuSaveRequest();
        input.setName("菜单分组验证");
        input.setRouteName("menu-test-" + UUID.randomUUID());
        input.setMenuType(type);
        input.setParentId(parentId);
        input.setRoutePath(type == AdminMenuTypeEnum.DIRECTORY ? "" : "/menu-test");
        input.setPermissionCode(type == AdminMenuTypeEnum.DIRECTORY ? "" : "workbench:read");
        return input;
    }

    /**
     * 保存后追踪当前测试拥有的菜单主键
     */
    private long create(MenuSaveRequest input) {
        adminPermissionService.saveMenu(input, principal());
        Long id = jdbcTemplate.queryForObject("SELECT id FROM shiwu_admin_menu WHERE route_name=?", Long.class, input.getRouteName());
        createdMenuIds.add(id);
        return id;
    }

    /**
     * 构建仅用于服务层业务规则测试的超级管理员身份
     */
    private SessionPrincipal principal() {
        SessionPrincipal principal = new SessionPrincipal();
        principal.setId("test-menu-grouping");
        principal.setRealm("ADMIN");
        principal.setRoleCodes(List.of("SUPER_ADMIN"));
        return principal;
    }

    /**
     * 校验预期业务异常
     */
    private void assertCode(MenuSaveRequest input, AdminErrorCode code) {
        assertThatThrownBy(() -> adminPermissionService.saveMenu(input, principal()))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }

    /**
     * 将并发任务中的业务结果转换为可断言的错误码
     */
    private int saveCode(MenuSaveRequest input) {
        try {
            adminPermissionService.saveMenu(input, principal());
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }
}
