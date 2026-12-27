package com.shiwu.mall.review;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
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
 * 正式评价脚本字段审计索引及重复初始化验证
 */
class ReviewSchemaTests {

    /**
     * 每明细唯一、无外键、可空默认值和字符容量符合数据库规范
     */
    @Test
    void schemaHasUniqueItemSnapshotsAuditDefaultsAndNullableColumns() throws Exception {
        try (Connection connection = connection()) {
            script(connection, "review_schema.sql");
            script(connection, "review_schema.sql");
            DatabaseMetaData metadata = connection.getMetaData();
            List<String> fields = new ArrayList<>();
            try (ResultSet columns = metadata.getColumns(null, null, "shiwu_review_record", null)) {
                while (columns.next()) {
                    String field = columns.getString("COLUMN_NAME");
                    fields.add(field);
                    assertThat(columns.getString("REMARKS")).isNotBlank();
                    assertThat(columns.getInt("NULLABLE")).isEqualTo("id".equals(field)
                            ? DatabaseMetaData.columnNoNulls : DatabaseMetaData.columnNullable);
                    if ("create_time".equals(field) || "update_time".equals(field)) {
                        assertThat(columns.getString("COLUMN_DEF")).contains("CURRENT_TIMESTAMP");
                    }
                    if (columns.getInt("DATA_TYPE") == Types.VARCHAR) {
                        int size = columns.getInt("COLUMN_SIZE");
                        assertThat(size & (size - 1)).isZero();
                    }
                }
            }
            assertThat(fields).contains("id", "member_id", "order_id", "order_item_id", "product_id", "product_name", "sku_name", "nickname",
                    "rating", "content", "status", "moderation_reason", "reply", "reply_time", "version", "create_time", "update_time", "create_by", "update_by");
            try (ResultSet tables = metadata.getTables(null, null, "shiwu_review_record", null)) {
                assertThat(tables.next()).isTrue();
                assertThat(tables.getString("REMARKS")).isEqualTo("拾物商城系统-商品评价模块-评价记录表");
            }
            try (ResultSet keys = metadata.getImportedKeys(null, null, "shiwu_review_record")) {
                assertThat(keys.next()).isFalse();
            }
            List<String> indexes = new ArrayList<>();
            try (ResultSet keys = metadata.getIndexInfo(null, null, "shiwu_review_record", false, false)) {
                while (keys.next()) {
                    indexes.add(keys.getString("INDEX_NAME"));
                }
            }
            assertThat(indexes).anyMatch(name -> name.startsWith("uk_order_item_id"));
            assertThat(indexes).contains("idx_product_id_status_create_time", "idx_member_id_create_time", "idx_status_create_time");
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_review_record(id,order_item_id) VALUES(1,100)");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_review_record(id,order_item_id) VALUES(2,100)"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }

    /**
     * 评价权限菜单仅授予超级管理员，重复执行不重复数据或刷新已有认证版本
     */
    @Test
    void initIsRepeatableAndSynchronizesSuperAdminVersionOnlyWhenGranting() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            script(connection, "authentication_schema.sql");
            script(connection, "authentication_init.sql");
            script(connection, "product_schema.sql");
            script(connection, "product_init.sql");
            statement.executeUpdate("INSERT INTO shiwu_admin_user(id,username,auth_version) VALUES(90001,'review_schema_admin',7)");
            statement.executeUpdate("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(90001,90001,3)");
            script(connection, "review_init.sql");
            assertThat(value(statement, "SELECT auth_version FROM shiwu_admin_user WHERE id=90001")).isEqualTo(8);
            script(connection, "review_init.sql");
            assertThat(value(statement, "SELECT auth_version FROM shiwu_admin_user WHERE id=90001")).isEqualTo(8);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_permission WHERE module='REVIEW'")).isEqualTo(3);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_role_permission rp JOIN shiwu_admin_permission p ON rp.permission_id=p.id WHERE p.module='REVIEW' AND rp.role_id=3")).isEqualTo(3);
            assertThat(value(statement, "SELECT COUNT(*) FROM shiwu_admin_menu WHERE route_name='reviews' AND route_path='/reviews' AND parent_id=10002")).isEqualTo(1);
        }
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:mem:review_schema_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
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
