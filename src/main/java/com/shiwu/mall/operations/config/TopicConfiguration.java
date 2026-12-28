package com.shiwu.mall.operations.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 提供可替换的专题UTC业务时钟
 */
@Configuration(proxyBeanMethods = false)
public class TopicConfiguration {

    /**
     * 使用UTC时钟比较活动有效期
     */
    @Bean
    public Clock topicClock() {
        return Clock.systemUTC();
    }
}

