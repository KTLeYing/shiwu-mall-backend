package com.shiwu.mall.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * 仅为 H2 测试加载脚本时适配索引名的 schema 级唯一限制
 */
public final class H2SqlScriptResources {

    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?s)(CREATE TABLE (?:IF NOT EXISTS )?`([^`]+)` \\()(.*?)(\\) ENGINE=)");

    private static final Pattern INDEX_NAME = Pattern.compile("((?:UNIQUE\\s+)?KEY\\s+`)([^`]+)(`)");

    /**
     * 禁止实例化测试资源工具类
     */
    private H2SqlScriptResources() {
    }

    /**
     * 从正式脚本派生测试资源，仅为索引名添加表名以避免 H2 跨表重名
     */
    public static Resource adapt(Resource resource) {
        if (!"authentication_schema.sql".equals(resource.getFilename())
                && !"trade_schema.sql".equals(resource.getFilename())
                && !"product_schema.sql".equals(resource.getFilename())
                && !"member_contact_upgrade.sql".equals(resource.getFilename())
                && !"notification_schema.sql".equals(resource.getFilename())
                && !"member_profile_upgrade.sql".equals(resource.getFilename())
                && !"member_engagement_schema.sql".equals(resource.getFilename())
                && !"search_schema.sql".equals(resource.getFilename())) {
            return resource;
        }
        try {
            String sql = resource.getContentAsString(StandardCharsets.UTF_8);
            if ("member_profile_upgrade.sql".equals(resource.getFilename())) {
                // 仅替换 MySQL 动态 DDL 包装，实际字段定义和补号条件仍由正式脚本派生
                sql = Pattern.compile("(?s)SET @member_profile_ddl = IF\\(.*?\\n  '(ALTER TABLE.*?)', 'SELECT 1'\\);\\s*PREPARE member_profile_statement FROM @member_profile_ddl;\\s*EXECUTE member_profile_statement;\\s*DEALLOCATE PREPARE member_profile_statement;")
                        .matcher(sql).replaceAll(match -> Matcher.quoteReplacement(match.group(1).replace("''", "'") + ";"));
                sql = sql.replace("ADD COLUMN `", "ADD COLUMN IF NOT EXISTS `")
                        .replace("ADD UNIQUE KEY `uk_member_no` (`member_no`)",
                                "ADD CONSTRAINT IF NOT EXISTS `shiwu_member_user_uk_member_no` UNIQUE (`member_no`)")
                        .replace("HEX(RANDOM_BYTES(8))", "UPPER(RAWTOHEX(SECURE_RAND(8)))");
            }
            if ("member_contact_upgrade.sql".equals(resource.getFilename())) {
                // 动态DDL仅移除MySQL包装，字段类型默认值及注释仍来自正式升级脚本
                sql = Pattern.compile("(?s)SET @member_contact_ddl = IF\\(.*?\\n  '(ALTER TABLE.*?)', 'SELECT 1'\\);\\s*PREPARE member_contact_statement FROM @member_contact_ddl;\\s*EXECUTE member_contact_statement;\\s*DEALLOCATE PREPARE member_contact_statement;")
                        .matcher(sql).replaceAll(match -> Matcher.quoteReplacement(match.group(1).replace("''", "'") + ";"));
                sql = sql.replace("ADD COLUMN `", "ADD COLUMN IF NOT EXISTS `");
            }
            // H2 默认字符比较已区分大小写，不支持 MySQL 的列级字符集排序声明
            sql = sql.replace(" COLLATE utf8mb4_bin", "");
            String adaptedSql = CREATE_TABLE.matcher(sql).replaceAll(table -> {
                String tableName = table.group(2);
                String body = INDEX_NAME.matcher(table.group(3)).replaceAll(index -> Matcher.quoteReplacement(
                        index.group(1) + tableName + "_" + index.group(2) + index.group(3)));
                return Matcher.quoteReplacement(table.group(1) + body + table.group(4));
            });
            return new ByteArrayResource(adaptedSql.getBytes(StandardCharsets.UTF_8),
                    resource.getDescription() + " 的 H2 索引名适配资源");
        } catch (IOException exception) {
            throw new UncheckedIOException("读取测试建表脚本失败", exception);
        }
    }
}
