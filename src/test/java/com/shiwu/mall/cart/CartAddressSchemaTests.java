package com.shiwu.mall.cart;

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
 * 验证购物车地址正式脚本默认值索引注释和无外键约定
 */
class CartAddressSchemaTests {

    /**
     * 数据库约束保障会员规格唯一其余字段可空并保留审计默认值
     */
    @Test
    void schemaPreservesDefaultsAuditFieldsAndMemberSkuUniqueness() throws Exception {
        ClassPathResource resource = new ClassPathResource("db/cart_address_schema.sql");
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:cart_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(resource), "UTF-8"));
            DatabaseMetaData metadata = connection.getMetaData();
            for (String table : List.of("shiwu_cart_item", "shiwu_member_address")) {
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
                    }
                }
                assertThat(fields).contains("id", "create_time", "update_time", "create_by", "update_by", "version");
                try (ResultSet keys = metadata.getImportedKeys(null, null, table)) {
                    assertThat(keys.next()).isFalse();
                }
                try (ResultSet tables = metadata.getTables(null, null, table, null)) {
                    assertThat(tables.next()).isTrue();
                    assertThat(tables.getString("REMARKS")).startsWith("拾物商城系统-");
                }
            }
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_cart_item (id, member_id, sku_id) VALUES (1, 1, 10)");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_cart_item (id, member_id, sku_id) VALUES (2, 1, 10)"))
                        .isInstanceOf(SQLException.class);
                statement.executeUpdate("INSERT INTO shiwu_cart_item (id, member_id, sku_id) VALUES (3, 2, 10)");
                try (ResultSet result = statement.executeQuery("SELECT quantity, selected, version, create_time, update_time FROM shiwu_cart_item WHERE id = 1")) {
                    assertThat(result.next()).isTrue();
                    assertThat(result.getInt("quantity")).isEqualTo(1);
                    assertThat(result.getInt("selected")).isEqualTo(1);
                    assertThat(result.getInt("version")).isZero();
                    assertThat(result.getTimestamp("create_time")).isNotNull();
                    assertThat(result.getTimestamp("update_time")).isNotNull();
                }
            }
        }
    }
}
