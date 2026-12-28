package com.shiwu.mall.notification;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.UUID;

import com.shiwu.mall.support.H2SqlScriptResources;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 从正式SQL派生H2资源验证字段、幂等升级、索引与权限初始化
 */
class NotificationSchemaTests {

    /**
     * 历史会员升级可重复执行，联系资料保持空值且审计时间不伪造
     */
    @Test
    void contactUpgradePreservesLegacyMissingData() throws Exception {
        try (Connection connection = connection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE shiwu_member_user(id BIGINT PRIMARY KEY,update_time TIMESTAMP)");
            statement.execute("INSERT INTO shiwu_member_user(id,update_time) VALUES(1,TIMESTAMP '2001-01-01 00:00:00')");
            execute(connection, "upgrade/member_contact_upgrade.sql");
            execute(connection, "upgrade/member_contact_upgrade.sql");
            try (ResultSet row = statement.executeQuery("SELECT email,phone,gender,birthday,email_notification_enabled,contact_version,update_time FROM shiwu_member_user WHERE id=1")) {
                assertThat(row.next()).isTrue();
                for (int column = 1; column <= 4; column++) {
                    assertThat(row.getObject(column)).isNull();
                }
                assertThat(row.getInt(5)).isEqualTo(1);
                assertThat(row.getInt(6)).isZero();
                assertThat(row.getString(7)).startsWith("2001-01-01");
            }
        }
    }

    /**
     * 正式通知schema幂等，事件键和消息投递关联唯一，不设外键
     */
    @Test
    void notificationTablesHaveUniqueKeysAndSafeDefaults() throws Exception {
        try (Connection connection = connection(); var statement = connection.createStatement()) {
            execute(connection, "db/notification_schema.sql");
            execute(connection, "db/notification_schema.sql");
            statement.execute("INSERT INTO shiwu_notification_message(id,event_key) VALUES(1,'one')");
            assertThatThrownBy(() -> statement.execute("INSERT INTO shiwu_notification_message(id,event_key) VALUES(2,'one')")).isInstanceOf(Exception.class);
            statement.execute("INSERT INTO shiwu_notification_delivery(id,message_id) VALUES(1,1)");
            assertThatThrownBy(() -> statement.execute("INSERT INTO shiwu_notification_delivery(id,message_id) VALUES(2,1)")).isInstanceOf(Exception.class);
            try (ResultSet row = statement.executeQuery("SELECT status,attempts,lease_token,lease_until,last_error FROM shiwu_notification_delivery WHERE id=1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo("PENDING");
                assertThat(row.getInt(2)).isZero();
                assertThat(row.getObject(3)).isNull();
                assertThat(row.getObject(4)).isNull();
                assertThat(row.getString(5)).isEmpty();
            }
        }
        String schema = new ClassPathResource("db/notification_schema.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(schema).contains("uk_event_key", "uk_message_id", "idx_status_next_attempt_time", "idx_status_lease_until", "DEFAULT CURRENT_TIMESTAMP", "COMMENT=");
        assertThat(schema).doesNotContain("FOREIGN KEY", "AUTO_INCREMENT", "ON UPDATE");
        String upgrade = new ClassPathResource("upgrade/member_contact_upgrade.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(upgrade).contains("information_schema.COLUMNS", "PREPARE", "COLUMN_NAME='birthday'", "COLUMN_NAME='contact_version'");
    }

    /**
     * 通用模块菜单及权限默认只授超级管理员，重复执行不再刷新认证版本
     */
    @Test
    void initializationIsRepeatableAndRefreshesSuperAdminOnce() throws Exception {
        try (Connection connection = connection(); var statement = connection.createStatement()) {
            execute(connection, "db/authentication_schema.sql");
            execute(connection, "db/authentication_init.sql");
            statement.execute("INSERT INTO shiwu_admin_user(id,username,auth_version) VALUES(1,'schema-admin',0)");
            statement.execute("INSERT INTO shiwu_admin_user_role(id,user_id,role_id) VALUES(1,1,3)");
            execute(connection, "db/notification_init.sql");
            execute(connection, "db/notification_init.sql");
            try (ResultSet row = statement.executeQuery("SELECT auth_version FROM shiwu_admin_user WHERE id=1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getLong(1)).isEqualTo(1);
            }
            try (ResultSet row = statement.executeQuery("SELECT parent_id,route_path FROM shiwu_admin_menu WHERE id=6901")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getLong(1)).isEqualTo(10001);
                assertThat(row.getString(2)).isEqualTo("/notifications");
            }
            try (ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM shiwu_admin_role_permission WHERE permission_id IN (6901,6902) AND role_id=3")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getInt(1)).isEqualTo(2);
            }
        }
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection("jdbc:h2:mem:notification_schema_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
    }

    private void execute(Connection connection, String file) {
        ScriptUtils.executeSqlScript(connection, new EncodedResource(H2SqlScriptResources.adapt(new ClassPathResource(file)), "UTF-8"));
    }
}
