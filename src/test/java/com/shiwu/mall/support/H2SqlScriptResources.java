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
            "(?s)(CREATE TABLE `([^`]+)` \\()(.*?)(\\) ENGINE=)");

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
        if (!"authentication_schema.sql".equals(resource.getFilename())) {
            return resource;
        }
        try {
            String sql = resource.getContentAsString(StandardCharsets.UTF_8);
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
