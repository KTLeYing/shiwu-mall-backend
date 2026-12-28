package com.shiwu.mall.member.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 独立有界认证邮件派发池，匿名接口不等待 SMTP 且不采用调用线程回退
 */
@Configuration(proxyBeanMethods = false)
public class MemberSecurityAsyncConfiguration {

    /**
     * 限制邮件并发与内存队列，关闭时至多等待十秒处理已有任务
     */
    @Bean("memberSecurityMailExecutor")
    public ThreadPoolTaskExecutor memberSecurityMailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("member-security-mail-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
