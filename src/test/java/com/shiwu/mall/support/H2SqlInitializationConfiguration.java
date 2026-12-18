package com.shiwu.mall.support;

import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.ApplicationDataSourceScriptDatabaseInitializer;
import org.springframework.boot.sql.autoconfigure.init.SqlInitializationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;

/**
 * 在测试类路径与 test 环境中复用正式 SQL 并适配 H2 索引名称限制
 */
@Configuration(proxyBeanMethods = false)
@Profile("test")
@EnableConfigurationProperties(SqlInitializationProperties.class)
public class H2SqlInitializationConfiguration {

    /**
     * 保留框架初始化顺序与脚本设置，仅转换 H2 加载资源中的索引名称
     */
    @Bean
    public ApplicationDataSourceScriptDatabaseInitializer dataSourceScriptDatabaseInitializer(
            DataSource dataSource, SqlInitializationProperties sqlInitializationProperties) {
        return new ApplicationDataSourceScriptDatabaseInitializer(dataSource, sqlInitializationProperties) {

            /**
             * 转换测试脚本资源后交由原初始化器执行
             */
            @Override
            protected void runScripts(Scripts scripts) {
                List<Resource> resources = new ArrayList<>();
                scripts.forEach(resource -> resources.add(H2SqlScriptResources.adapt(resource)));
                super.runScripts(new Scripts(resources).continueOnError(scripts.isContinueOnError())
                        .separator(scripts.getSeparator()).encoding(scripts.getEncoding()));
            }
        };
    }
}
