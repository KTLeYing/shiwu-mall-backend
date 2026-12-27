package com.shiwu.mall.notification.config;

import com.shiwu.mall.notification.service.NotificationDeliveryWorker;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 仅显式开启邮件任务时执行定时扫描
 */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.notification.worker-enabled", havingValue = "true")
public class NotificationSchedulingConfiguration {

    private final NotificationDeliveryWorker notificationDeliveryWorker;

    /**
     * 多实例依赖数据库租约竞争任务
     */
    @Scheduled(fixedDelayString = "${app.notification.poll-interval-ms:5000}")
    public void process() {
        notificationDeliveryWorker.processBatch();
    }
}
