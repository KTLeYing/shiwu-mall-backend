package com.shiwu.mall.coupon;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 校验优惠券正式脚本约束、审计默认值及唯一领取索引
 */
class CouponSchemaTests {

    /**
     * 正式表仅主键非空，不设置外键且同会员同模板唯一
     */
    @Test
    void couponTablesPreserveNullabilityAuditAndUniqueKeys() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:coupon_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource("db/coupon_schema.sql"), "UTF-8"));
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_coupon_template", "shiwu_coupon_member")) {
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
                statement.executeUpdate("INSERT INTO shiwu_coupon_template (id,name,total_count) VALUES (1,'模板',1)");
                statement.executeUpdate("INSERT INTO shiwu_coupon_member (id,template_id,member_id) VALUES (1,1,10)");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_coupon_member (id,template_id,member_id) VALUES (2,1,10)"))
                        .isInstanceOf(SQLException.class);
                statement.executeUpdate("INSERT INTO shiwu_coupon_member (id,template_id,member_id) VALUES (3,1,11)");
                try (ResultSet row = statement.executeQuery("SELECT issued_count,status,version FROM shiwu_coupon_template WHERE id=1")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getInt("issued_count")).isZero();
                    assertThat(row.getInt("status")).isEqualTo(1);
                    assertThat(row.getInt("version")).isZero();
                }
                try (ResultSet row = statement.executeQuery("SELECT status,order_id FROM shiwu_coupon_member WHERE id=1")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getString("status")).isEqualTo("AVAILABLE");
                    assertThat(row.getLong("order_id")).isZero();
                }
            }
        }
    }

    /**
     * 新库和可重复升级脚本都保存订单优惠快照，升级先检查列存在性
     */
    @Test
    void freshAndRepeatableUpgradeDeclareDiscountSnapshots() throws Exception {
        String schema = new ClassPathResource("db/trade_schema.sql").getContentAsString(StandardCharsets.UTF_8);
        String upgrade = new ClassPathResource("upgrade/coupon_upgrade.sql").getContentAsString(StandardCharsets.UTF_8);
        for (String column : List.of("coupon_id", "coupon_name", "discount_amount")) {
            assertThat(schema).contains("`" + column + "`");
            assertThat(upgrade).contains("column_name='" + column + "'", "ADD COLUMN `" + column + "`");
        }
        assertThat(upgrade).contains("information_schema.columns", "PREPARE", "DEALLOCATE PREPARE");
        assertThat(upgrade.toUpperCase(Locale.ROOT)).doesNotContain("NOT NULL", "FOREIGN KEY", "ON UPDATE");
    }
}
