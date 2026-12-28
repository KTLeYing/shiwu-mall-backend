package com.shiwu.mall.auth;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.shiwu.mall.support.H2SqlScriptResources;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证普通初始化脚本、表名前缀及数据库默认值
 */
class AuthenticationSchemaTests {

    private static final List<String> TABLES = List.of("shiwu_member_user", "shiwu_member_avatar", "shiwu_member_verified_email", "shiwu_admin_user",
            "shiwu_admin_role", "shiwu_admin_permission", "shiwu_admin_user_role",
            "shiwu_admin_role_permission", "shiwu_admin_menu", "shiwu_admin_audit_log");

    private Connection connection;

    /**
     * 每项测试在独立数据库执行真实建表与初始化脚本
     */
    @BeforeEach
    void initializeDatabase() throws Exception {
        ClassPathResource schema = new ClassPathResource("db/authentication_schema.sql");
        ClassPathResource data = new ClassPathResource("db/authentication_init.sql");
        assertThat(schema.exists()).as("普通建表脚本应存在").isTrue();
        assertThat(data.exists()).as("普通初始化脚本应存在").isTrue();
        connection = DriverManager.getConnection("jdbc:h2:mem:schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
        ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(schema), "UTF-8"));
        ScriptUtils.executeSqlScript(connection, new EncodedResource(data, "UTF-8"));
    }

    /**
     * 释放本项测试的数据库连接
     */
    @AfterEach
    void closeDatabase() throws Exception {
        if (connection != null) {
            connection.close();
        }
    }

    /**
     * 只创建明确登记的系统业务表，不创建迁移记录表
     */
    @Test
    void createsPrefixedTablesWithoutMigrationHistory() throws Exception {
        List<String> actual = new ArrayList<>();
        try (ResultSet tables = connection.getMetaData().getTables(null, "public", "%", null)) {
            while (tables.next()) {
                actual.add(tables.getString("TABLE_NAME"));
            }
        }
        assertThat(actual).containsExactlyInAnyOrderElementsOf(TABLES);
    }

    /**
     * 非主键字段均允许空值并具备默认值，所有表包含四个审计字段
     */
    @Test
    void businessColumnsAreNullableAndHaveDefaults() throws Exception {
        for (String table : TABLES) {
            List<String> columns = new ArrayList<>();
            try (ResultSet fields = connection.getMetaData().getColumns(null, "public", table, "%")) {
                while (fields.next()) {
                    String name = fields.getString("COLUMN_NAME");
                    columns.add(name);
                    assertThat(fields.getString("REMARKS")).as(table + "." + name + " 中文注释").isNotBlank();
                    if (!"id".equals(name)) {
                        assertThat(fields.getInt("NULLABLE")).as(table + "." + name)
                                .isEqualTo(DatabaseMetaData.columnNullable);
                        assertThat(fields.getString("COLUMN_DEF")).as(table + "." + name + " 默认值").isNotNull();
                    }
                }
            }
            assertThat(columns).contains("create_time", "update_time", "create_by", "update_by");
        }
    }

    /**
     * 关联关系不再由数据库外键限制
     */
    @Test
    void associationTablesHaveNoForeignKeys() throws Exception {
        for (String table : TABLES) {
            try (ResultSet keys = connection.getMetaData().getImportedKeys(null, "public", table)) {
                assertThat(keys.next()).as(table + " 不应有外键").isFalse();
            }
        }
        try (var statement = connection.createStatement()) {
            assertThat(statement.executeUpdate("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) "
                    + "VALUES(9001,999001,999002)")).isEqualTo(1);
        }
    }

    /**
     * 默认值可用，显式空值由业务决定，用户名唯一索引仍然防重
     */
    @Test
    void defaultsAndUniqueIndexesRemainEffective() throws Exception {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO shiwu_member_user(id) VALUES(9001)");
            try (ResultSet row = statement.executeQuery("SELECT * FROM shiwu_member_user WHERE id=9001")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString("username")).isEmpty();
                assertThat(row.getInt("status")).isEqualTo(1);
                assertThat(row.getTimestamp("create_time")).isNotNull();
                assertThat(row.getString("create_by")).isEmpty();
            }
            statement.executeUpdate("UPDATE shiwu_member_user SET username=NULL,status=NULL WHERE id=9001");
            statement.executeUpdate("INSERT INTO shiwu_member_user(id,username) VALUES(9002,'same_user')");
            assertThatThrownBy(() -> statement.executeUpdate(
                    "INSERT INTO shiwu_member_user(id,username) VALUES(9003,'same_user')"))
                    .isInstanceOf(SQLException.class);
        }
    }

    /**
     * 升级脚本可重入且仅验证邮箱绑定唯一，普通联系邮箱仍可重复
     */
    @Test
    void verifiedEmailUpgradePreservesContactDuplicatesAndEnforcesBothUniqueKeys() throws Exception {
        ClassPathResource upgrade = new ClassPathResource("upgrade/member_security_upgrade.sql");
        ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(upgrade), "UTF-8"));
        ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(upgrade), "UTF-8"));
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO shiwu_member_user(id,username,email) VALUES(9101,'binding_one','shared@example.test')");
            statement.executeUpdate("INSERT INTO shiwu_member_user(id,username,email) VALUES(9102,'binding_two','shared@example.test')");
            statement.executeUpdate("INSERT INTO shiwu_member_verified_email(id,member_id,verified_email) VALUES(9201,9101,'shared@example.test')");
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_member_verified_email(id,member_id,verified_email) VALUES(9202,9102,'shared@example.test')"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_member_verified_email(id,member_id,verified_email) VALUES(9203,9101,'other@example.test')"))
                    .isInstanceOf(SQLException.class);
        }
    }

    /**
     * 初始化三个角色、权限关系、工作台及通用模块父目录
     */
    @Test
    void initializesRolesAndPermissionsWithRootMenus() throws Exception {
        try (var statement = connection.createStatement()) {
            try (ResultSet roles = statement.executeQuery("SELECT COUNT(*) FROM shiwu_admin_role")) {
                roles.next();
                assertThat(roles.getInt(1)).isEqualTo(3);
            }
            try (ResultSet permissions = statement.executeQuery("SELECT COUNT(*) FROM shiwu_admin_role_permission WHERE role_id=3")) {
                permissions.next();
                assertThat(permissions.getInt(1)).isEqualTo(4);
            }
            try (ResultSet menus = statement.executeQuery("SELECT COUNT(*) FROM shiwu_admin_menu WHERE parent_id=0")) {
                menus.next();
                assertThat(menus.getInt(1)).isEqualTo(2);
            }
            try (ResultSet menu = statement.executeQuery("SELECT parent_id FROM shiwu_admin_menu WHERE route_name='accounts'")) {
                assertThat(menu.next()).isTrue();
                assertThat(menu.getLong(1)).isEqualTo(10001L);
            }
        }
    }
}
