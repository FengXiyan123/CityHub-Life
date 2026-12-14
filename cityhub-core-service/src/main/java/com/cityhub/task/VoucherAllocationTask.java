package com.cityhub.task;

import com.cityhub.operate.VoucherSubscribeOperate;
import com.cityhub.service.IVoucherOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * @program:CityHub-Life重构版
 * @description: 仅在库存变更提交成功后尝试分配，失败保留候补顺位
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VoucherAllocationTask {
    public record StockReleased(Long voucherId, Long excludeUserId, int quantity) {}

    private final IVoucherOrderService orders;
    private final ThreadPoolTaskExecutor voucherExecutor;
    private final VoucherSubscribeOperate subscriptions;
    private final StringRedisTemplate redis;

    @Bean
    public static ThreadPoolTaskExecutor voucherExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(512);
        executor.setThreadNamePrefix("voucher-allocation-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        return executor;
    }

    @TransactionalEventListener
    public void afterStockReleased(StockReleased event) {
        allocate(event);
    }

    @Scheduled(fixedDelayString = "${seckill.subscription.retry-scan-ms:1000}")
    public void retryReleasedStock() {
        String key = subscriptions.retryKey();
        for (String id : redis.opsForZSet().rangeByScore(key, 0, System.currentTimeMillis(), 0, 50)) {
            if (Long.valueOf(1).equals(redis.opsForZSet().remove(key, id))) {
                allocate(new StockReleased(Long.valueOf(id), null, 100));
            }
        }
    }

    private void allocate(StockReleased event) {
        voucherExecutor.execute(() -> {
            try {
                int batch = Math.min(100, event.quantity());
                for (int i = 0; i < batch; i++) {
                    if (!orders.autoIssueVoucherToEarliestSubscriber(event.voucherId(), event.excludeUserId())) {
                        return;
                    }
                }
                if (batch == 100) {
                    subscriptions.retryLater(event.voucherId());
                }
            } catch (RuntimeException ex) {
                log.warn("候补分配未完成，保留排队位置 voucherId={}", event.voucherId(), ex);
                subscriptions.retryLater(event.voucherId());
            }
        });
    }
}
