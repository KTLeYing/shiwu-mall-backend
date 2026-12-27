package com.shiwu.mall.member;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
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
 * 验证收藏浏览正式脚本可重复执行与字段审计索引和无外键约定
 */
class MemberEngagementSchemaTests {

    /**
     * 正式脚本重复执行后保留数据，会员商品唯一约束与分页索引正确
     */
    @Test
    void schemaIsRepeatableAndPreservesNullableDefaultsAuditAndUniqueOwnership() throws Exception {
        ClassPathResource resource = new ClassPathResource("db/member_engagement_schema.sql");
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:engagement_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            EncodedResource encodedResource = new EncodedResource(H2SqlScriptResources.adapt(resource), "UTF-8");
            ScriptUtils.executeSqlScript(connection, encodedResource);
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_member_favorite", "shiwu_member_browse")) {
                List<String> fields = new ArrayList<>();
                try (ResultSet columns = metadata.getColumns(null, null, table, null)) {
                    while (columns.next()) {
                        String field = columns.getString("COLUMN_NAME");
                        fields.add(field);
                        assertThat(columns.getString("REMARKS")).isNotBlank();
                        assertThat(columns.getInt("NULLABLE")).isEqualTo("id".equals(field)
                                ? DatabaseMetaData.columnNoNulls : DatabaseMetaData.columnNullable);
                        if (!"id".equals(field)) {
                            assertThat(columns.getString("COLUMN_DEF")).isNotNull();
                        }
                        if ("product_name".equals(field)) {
                            assertThat(columns.getInt("COLUMN_SIZE")).isEqualTo(128);
                        }
                    }
                }
                assertThat(fields).contains("id", "member_id", "product_id", "product_name", "cover_id",
                        "create_time", "update_time", "create_by", "update_by");
                if (table.endsWith("browse")) {
                    assertThat(fields).contains("visited_time");
                }
                try (ResultSet keys = metadata.getImportedKeys(null, null, table)) {
                    assertThat(keys.next()).isFalse();
                }
                try (ResultSet tables = metadata.getTables(null, null, table, null)) {
                    assertThat(tables.next()).isTrue();
                    assertThat(tables.getString("REMARKS")).startsWith("拾物商城系统-会员-");
                }
                List<String> indexedFields = new ArrayList<>();
                try (ResultSet indexes = metadata.getIndexInfo(null, null, table, false, false)) {
                    while (indexes.next()) {
                        indexedFields.add(indexes.getString("COLUMN_NAME"));
                    }
                }
                assertThat(indexedFields).contains("member_id", "product_id", "id",
                        table.endsWith("browse") ? "visited_time" : "create_time");
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("INSERT INTO " + table + "(id,member_id,product_id) VALUES(1,1,10)");
                    assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO " + table + "(id,member_id,product_id) VALUES(2,1,10)"))
                            .isInstanceOf(SQLException.class);
                    statement.executeUpdate("INSERT INTO " + table + "(id,member_id,product_id) VALUES(3,2,10)");
                    try (ResultSet result = statement.executeQuery("SELECT product_name,cover_id,create_time,update_time,create_by,update_by FROM " + table + " WHERE id=1")) {
                        assertThat(result.next()).isTrue();
                        assertThat(result.getString("product_name")).isEmpty();
                        assertThat(result.getLong("cover_id")).isZero();
                        assertThat(result.getTimestamp("create_time")).isNotNull();
                        assertThat(result.getTimestamp("update_time")).isNotNull();
                        assertThat(result.getString("create_by")).isEmpty();
                        assertThat(result.getString("update_by")).isEmpty();
                    }
                }
            }
            ScriptUtils.executeSqlScript(connection, encodedResource);
            try (var statement = connection.createStatement();
                    ResultSet records = statement.executeQuery("SELECT COUNT(*) FROM shiwu_member_favorite")) {
                assertThat(records.next()).isTrue();
                assertThat(records.getInt(1)).isEqualTo(2);
            }
        }
    }
}
