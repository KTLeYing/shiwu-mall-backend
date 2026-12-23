package com.shiwu.mall.payment;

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
 * 校验正式支付脚本审计约定和成功记录唯一约束
 */
class PaymentSchemaTests {

    /**
     * 重复初始化安全，失败可多次，成功订单唯一且所有字段带中文说明
     */
    @Test
    void paymentSchemaHasAuditDefaultsAndOneSuccessPerOrder() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:payment_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            EncodedResource resource = new EncodedResource(new ClassPathResource("db/payment_schema.sql"), "UTF-8");
            ScriptUtils.executeSqlScript(connection, resource);
            ScriptUtils.executeSqlScript(connection, resource);
            DatabaseMetaData metadata = connection.getMetaData();
            List<String> fields = new ArrayList<>();
            try (ResultSet columns = metadata.getColumns(null, null, "shiwu_payment_record", null)) {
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
            assertThat(fields).contains("id", "order_id", "member_id", "amount", "status", "create_time", "update_time", "create_by", "update_by");
            try (ResultSet keys = metadata.getImportedKeys(null, null, "shiwu_payment_record")) {
                assertThat(keys.next()).isFalse();
            }
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_payment_record (id,order_id,status) VALUES (1,100,'FAILED'),(2,100,'FAILED')");
                statement.executeUpdate("INSERT INTO shiwu_payment_record (id,order_id,status,success_order_id) VALUES (3,100,'SUCCESS',100)");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_payment_record (id,order_id,status,success_order_id) VALUES (4,100,'SUCCESS',100)"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }
}
