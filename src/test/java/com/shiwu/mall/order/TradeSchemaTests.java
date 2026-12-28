package com.shiwu.mall.order;

import java.sql.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 校验交易正式脚本审计字段、中文注释和跨实例幂等索引
 */
class TradeSchemaTests {

    /**
     * 全部交易表遵守仅主键非空、无外键和审计时间默认值约束
     */
    @Test
    void tradeTablesPreserveNullabilityCommentsAuditAndUniqueKeys() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:trade_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource("db/trade_schema.sql"), "UTF-8"));
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_order_info", "shiwu_order_item", "shiwu_order_operation",
                    "shiwu_inventory_reservation", "shiwu_inventory_log")) {
                List<String> fields = new ArrayList<>();
                try (ResultSet columns = metadata.getColumns(null, null, table, null)) {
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
                assertThat(fields).contains("id", "create_time", "update_time", "create_by", "update_by");
                try (ResultSet keys = metadata.getImportedKeys(null, null, table)) {
                    assertThat(keys.next()).isFalse();
                }
                try (ResultSet tables = metadata.getTables(null, null, table, null)) {
                    assertThat(tables.next()).isTrue();
                    assertThat(tables.getString("REMARKS")).startsWith("拾物商城系统-");
                }
            }
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_order_info (id,order_no,member_id,request_key) VALUES (1,'one',10,'key')");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_order_info (id,order_no,member_id,request_key) VALUES (2,'two',10,'key')"))
                        .isInstanceOf(SQLException.class);
                statement.executeUpdate("INSERT INTO shiwu_order_info (id,order_no,member_id,request_key) VALUES (3,'three',11,'key')");
                statement.executeUpdate("INSERT INTO shiwu_inventory_reservation (id,order_id,sku_id) VALUES (1,1,10)");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_inventory_reservation (id,order_id,sku_id) VALUES (2,1,10)"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }

    /**
     * 新库与已有库脚本均声明预占字段，不引入迁移工具或数据库自动更新
     */
    @Test
    void freshAndUpgradeScriptsDeclareNullableReservedStock() throws Exception {
        String schema = new ClassPathResource("db/product_schema.sql").getContentAsString(StandardCharsets.UTF_8);
        String upgrade = new ClassPathResource("upgrade/trade_upgrade.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(schema).contains("`reserved_stock` int DEFAULT 0 COMMENT '预占库存'");
        assertThat(upgrade).startsWith("ALTER TABLE `shiwu_product_sku` ADD COLUMN `reserved_stock` int DEFAULT 0");
        assertThat(upgrade.toUpperCase(Locale.ROOT)).doesNotContain("NOT NULL", "FOREIGN KEY", "ON UPDATE");
    }
}
