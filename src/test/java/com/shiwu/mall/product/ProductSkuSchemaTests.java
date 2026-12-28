package com.shiwu.mall.product;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import com.shiwu.mall.support.H2SqlScriptResources;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 校验正式规格表组合唯一约束和保留数据的升级声明
 */
class ProductSkuSchemaTests {

    /**
     * 同商品可保存不同组合，默认组合与重复组合仍具有唯一约束
     */
    @Test
    void productSkuUniquenessIncludesCanonicalCombination() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:sku_schema_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "")) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    H2SqlScriptResources.adapt(new ClassPathResource("db/product_schema.sql")), "UTF-8"));
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id) VALUES (1,10)");
                statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id,spec_key) VALUES (2,10,'2:颜色1:红')");
                statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id,spec_key) VALUES (3,10,'2:颜色1:蓝')");
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id) VALUES (4,10)"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id,spec_key) VALUES (5,10,'2:颜色1:红')"))
                        .isInstanceOf(SQLException.class);
                statement.executeUpdate("INSERT INTO shiwu_product_sku (id,product_id,spec_key) VALUES (6,11,'2:颜色1:红')");
            }
        }
    }

    /**
     * 升级使用元数据保护每次结构变更且不删除历史商品、规格或订单
     */
    @Test
    void upgradeGuardsEveryAlterAndPreservesExistingBusinessRows() throws Exception {
        String upgrade = new ClassPathResource("upgrade/product_sku_upgrade.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(upgrade).contains("information_schema.columns", "information_schema.statistics", "DATABASE()",
                "uk_product_id_spec_key", "DROP INDEX `uk_product_id`", "`sku_name`", "DEFAULT ''默认规格''");
        assertThat(upgrade).doesNotContain("DELETE FROM", "DROP TABLE", "TRUNCATE", "NOT NULL");
        assertThat(upgrade.split("SET @sku_upgrade_sql", -1)).hasSize(10);
        assertThat(upgrade.split("DEALLOCATE PREPARE", -1)).hasSize(10);
    }
}
