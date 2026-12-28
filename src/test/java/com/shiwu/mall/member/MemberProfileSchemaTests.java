package com.shiwu.mall.member;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import com.shiwu.mall.support.H2SqlScriptResources;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证正式升级 SQL 派生脚本的重复执行和历史补号边界
 */
class MemberProfileSchemaTests {

    /**
     * 旧表升级两次不覆盖已有编号和审计时间，空编号全部补齐
     */
    @Test
    void upgradeIsRepeatableAndBackfillsOnlyMissingNumbers() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:profile_upgrade_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", ""); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE shiwu_member_user(id BIGINT PRIMARY KEY,username VARCHAR(32),update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,update_by VARCHAR(64) DEFAULT '')");
            statement.execute("INSERT INTO shiwu_member_user(id,username,update_time) VALUES(1,'legacy',TIMESTAMP '2001-01-01 00:00:00')");
            executeUpgrade(connection);
            String number;
            String updateTime;
            try (ResultSet row = statement.executeQuery("SELECT member_no,profile_version,update_time,update_by FROM shiwu_member_user WHERE id=1")) {
                assertThat(row.next()).isTrue();
                number = row.getString(1);
                updateTime = row.getString(3);
                assertThat(number).matches("SW[0-9A-F]{16}");
                assertThat(row.getInt(2)).isZero();
                assertThat(updateTime).doesNotStartWith("2001");
                assertThat(row.getString(4)).isEqualTo("SYSTEM");
            }
            statement.execute("INSERT INTO shiwu_member_user(id,username,member_no) VALUES(2,'empty','')");
            executeUpgrade(connection);
            executeUpgrade(connection);
            try (ResultSet row = statement.executeQuery("SELECT member_no,update_time FROM shiwu_member_user WHERE id=1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo(number);
                assertThat(row.getString(2)).isEqualTo(updateTime);
            }
            try (ResultSet row = statement.executeQuery("SELECT member_no FROM shiwu_member_user WHERE id=2")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).matches("SW[0-9A-F]{16}").isNotEqualTo(number);
            }
            assertThatThrownBy(() -> statement.execute("INSERT INTO shiwu_member_user(id,member_no) VALUES(3,'" + number + "')"))
                    .isInstanceOf(SQLException.class);
            statement.execute("INSERT INTO shiwu_member_avatar(id,member_id) VALUES(10,1)");
            assertThatThrownBy(() -> statement.execute("INSERT INTO shiwu_member_avatar(id,member_id) VALUES(11,1)"))
                    .isInstanceOf(SQLException.class);
        }
    }

    /**
     * MySQL 正式脚本显式检查字段索引且使用随机编号，不引用内部 ID
     */
    @Test
    void mysqlUpgradeDeclaresIdempotencyAndPrivateAvatarSchema() throws Exception {
        String sql = new ClassPathResource("upgrade/member_profile_upgrade.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(sql).contains("information_schema.COLUMNS", "information_schema.STATISTICS", "COLUMN_NAME='member_no'",
                "COLUMN_NAME='profile_version'", "INDEX_NAME='uk_member_no'", "CONCAT('SW',HEX(RANDOM_BYTES(8)))",
                "WHERE `member_no` IS NULL OR `member_no`=''", "CREATE TABLE IF NOT EXISTS `shiwu_member_avatar`",
                "UNIQUE KEY `uk_member_id`", "mediumblob DEFAULT NULL");
        assertThat(sql).doesNotContain("FOREIGN KEY", "AUTO_INCREMENT", "ON UPDATE", "CONCAT('SW',`id`");
    }

    private void executeUpgrade(Connection connection) {
        ScriptUtils.executeSqlScript(connection, new EncodedResource(
                H2SqlScriptResources.adapt(new ClassPathResource("upgrade/member_profile_upgrade.sql")), "UTF-8"));
    }
}
