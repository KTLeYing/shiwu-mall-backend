package com.shiwu.mall.search;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.shiwu.mall.support.H2SqlScriptResources;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正式搜索脚本元数据、唯一约束及权限初始化检查
 */
class SearchSchemaTests {

    /**
     * 审计默认值、无自增无外键及唯一索引由实际数据库验证
     */
    @Test
    void schemaAuditsDefaultsAndUniqueKeywords() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            script(connection, "search_schema.sql");
            script(connection, "search_schema.sql");
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_search_history", "shiwu_search_hot_keyword", "shiwu_search_lock")) {
                List<String> names = new ArrayList<>();
                try (ResultSet columns = metadata.getColumns(null, null, table, null)) {
                    while (columns.next()) {
                        String field = columns.getString("COLUMN_NAME");
                        names.add(field);
                        assertThat(columns.getString("REMARKS")).isNotBlank();
                        assertThat(columns.getString("IS_AUTOINCREMENT")).isEqualTo("NO");
                        assertThat(columns.getInt("NULLABLE")).isEqualTo("id".equals(field)
                                ? DatabaseMetaData.columnNoNulls : DatabaseMetaData.columnNullable);
                        if (!"id".equals(field)) {
                            assertThat(columns.getString("COLUMN_DEF")).isNotNull();
                        }
                        if ("keyword".equals(field)) {
                            assertThat(columns.getInt("COLUMN_SIZE")).isEqualTo(128);
                        }
                    }
                }
                assertThat(names).contains("id", "create_time", "update_time", "create_by", "update_by");
                try (ResultSet keys = metadata.getImportedKeys(null, null, table)) {
                    assertThat(keys.next()).isFalse();
                }
            }
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_search_lock WHERE id=1")).isEqualTo(1);
            statement.executeUpdate("INSERT INTO shiwu_search_history(id,member_id,keyword) VALUES(10,1,'same')");
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_search_history(id,member_id,keyword) VALUES(11,1,'same')")).isInstanceOf(SQLException.class);
            statement.executeUpdate("INSERT INTO shiwu_search_history(id,member_id,keyword) VALUES(12,2,'same')");
            statement.executeUpdate("INSERT INTO shiwu_search_hot_keyword(id,keyword) VALUES(10,'same')");
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_search_hot_keyword(id,keyword) VALUES(11,'same')")).isInstanceOf(SQLException.class);
        }
    }

    /**
     * 重复初始化不重复授权、不重复递增认证版本且不改变普通角色权限
     */
    @Test
    void initGrantsOnlySuperAdminAndIsRepeatable() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            script(connection, "authentication_schema.sql");
            script(connection, "authentication_init.sql");
            script(connection, "product_init.sql");
            statement.executeUpdate("INSERT INTO shiwu_admin_user(id,username,auth_version) VALUES(90001,'search_schema_admin',7)");
            statement.executeUpdate("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(90001,90001,3)");
            script(connection, "search_init.sql");
            assertThat(value(statement, "SELECT auth_version FROM shiwu_admin_user WHERE id=90001")).isEqualTo(8);
            script(connection, "search_init.sql");
            assertThat(value(statement, "SELECT auth_version FROM shiwu_admin_user WHERE id=90001")).isEqualTo(8);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_permission WHERE module='SEARCH'")).isEqualTo(2);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_role_permission rp JOIN shiwu_admin_permission p ON p.id=rp.permission_id WHERE p.module='SEARCH' AND rp.role_id=3")).isEqualTo(2);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_role_permission rp JOIN shiwu_admin_permission p ON p.id=rp.permission_id WHERE p.module='SEARCH' AND rp.role_id!=3")).isZero();
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_menu WHERE parent_id=10003 AND sort_order=30 "
                    + "AND route_name='search-hot-keywords' AND route_path='/search-hot-keywords' AND permission_code='search:read'")).isEqualTo(1);
        }
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:mem:search_schema_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
    }

    private void script(Connection connection, String file) {
        ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(new ClassPathResource("db/" + file)), "UTF-8"));
    }

    private long value(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getLong(1);
        }
    }
}
