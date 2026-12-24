package com.shiwu.mall.refund;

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
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 校验正式退款脚本审计约定和每订单唯一约束
 */
class RefundSchemaTests {

    /**
     * 重复初始化安全，每订单售后唯一且所有字段带中文说明
     */
    @Test
    void refundSchemaHasAuditDefaultsAndOneRefundPerOrder() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:refund_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            EncodedResource resource = new EncodedResource(new ClassPathResource("db/refund_schema.sql"), "UTF-8");
            ScriptUtils.executeSqlScript(connection, resource);
            ScriptUtils.executeSqlScript(connection, resource);
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_refund_info", "shiwu_refund_operation")) {
                try (ResultSet tableMetadata = metadata.getTables(null, null, table, null)) {
                    assertThat(tableMetadata.next()).isTrue();
                    assertThat(tableMetadata.getString("REMARKS")).contains("拾物商城系统-售后模块");
                }
                List<String> auditedFields = new ArrayList<>();
                try (ResultSet columns = metadata.getColumns(null, null, table, null)) {
                    while (columns.next()) {
                        String name = columns.getString("COLUMN_NAME");
                        auditedFields.add(name);
                        assertThat(columns.getString("REMARKS")).isNotBlank();
                        assertThat(columns.getInt("NULLABLE")).isEqualTo("id".equals(name)
                                ? DatabaseMetaData.columnNoNulls : DatabaseMetaData.columnNullable);
                        if ("create_time".equals(name) || "update_time".equals(name)) {
                            assertThat(columns.getString("COLUMN_DEF")).contains("CURRENT_TIMESTAMP");
                        }
                    }
                }
                assertThat(auditedFields).contains("id", "create_time", "update_time", "create_by", "update_by");
                try (ResultSet keys = metadata.getImportedKeys(null, null, table)) {
                    assertThat(keys.next()).isFalse();
                }
            }
            List<String> indexNames = new ArrayList<>();
            try (ResultSet indexes = metadata.getIndexInfo(null, null, "shiwu_refund_info", false, false)) {
                while (indexes.next()) {
                    indexNames.add(indexes.getString("INDEX_NAME"));
                }
            }
            // H2 将唯一约束的物理索引追加 _INDEX 后缀，约束唯一性另以重复插入验证
            assertThat(indexNames).anyMatch(name -> name.startsWith("uk_order_id"));
            assertThat(indexNames).contains("idx_member_id_status", "idx_status_create_time");
            try (ResultSet versionColumn = metadata.getColumns(null, null, "shiwu_refund_info", "version")) {
                assertThat(versionColumn.next()).isTrue();
                assertThat(versionColumn.getString("COLUMN_DEF")).isEqualTo("0");
            }
            List<String> fields = new ArrayList<>();
            try (ResultSet columns = metadata.getColumns(null, null, "shiwu_refund_info", null)) {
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
            assertThat(fields).contains("id", "order_id", "member_id", "order_no", "reason", "review_reason", "review_time", "amount", "status", "version", "create_time", "update_time", "create_by", "update_by");
            try (ResultSet keys = metadata.getImportedKeys(null, null, "shiwu_refund_info")) {
                assertThat(keys.next()).isFalse();
            }
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_refund_info (id,order_id,status) VALUES (1,100,'REJECTED')");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_refund_info (id,order_id,status) VALUES (2,100,'PENDING')"))
                        .isInstanceOf(SQLException.class);
                try (ResultSet operationColumns = metadata.getColumns(null, null, "shiwu_refund_operation", "description")) {
                    assertThat(operationColumns.next()).isTrue();
                    assertThat(operationColumns.getInt("COLUMN_SIZE")).isEqualTo(512);
                }
            }
        }
    }
}
