package com.shiwu.mall.order.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import com.shiwu.mall.order.mapper.OrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 普通读取最早到期的一百单，各单事务由独立生命周期 Bean 执行
 */
@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.order.close-job-enabled", havingValue = "true")
public class OrderCloseJob {

    private final OrderMapper orderMapper;
    private final OrderLifecycleService orderLifecycleService;

    /**
     * 多实例可重复扫描同一批，失败单记录日志后继续处理其他订单
     */
    @Scheduled(fixedDelayString = "${app.order.close-delay-ms:30000}")
    public void scan() {
        for (String id : orderMapper.expiredIds(LocalDateTime.now(ZoneOffset.UTC))) {
            try {
                orderLifecycleService.closeExpired(id);
            } catch (RuntimeException exception) {
                log.error("[订单履约处理]超时关单失败, orderId={}", id, exception);
            }
        }
    }
}
