package com.shiwu.mall.order.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 仅显式开启关单任务时启动调度，避免认证单独部署或测试访问订单表
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.order.close-job-enabled", havingValue = "true")
public class OrderCloseSchedulingConfiguration {

}
