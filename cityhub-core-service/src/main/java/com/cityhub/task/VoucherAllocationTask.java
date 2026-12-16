package com.cityhub.task;

import com.cityhub.delay.ConsumerTask;
import com.cityhub.operate.VoucherSubscribeOperate;
import com.cityhub.service.IVoucherOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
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
public class VoucherAllocationTask implements ConsumerTask {
    public record StockReleased(Long voucherId, Long excludeUserId, int quantity) {}

    private final IVoucherOrderService orders;
    private final ThreadPoolTaskExecutor voucherExecutor;
    private final VoucherSubscribeOperate subscriptions;
    @Value("${seckill.subscription.retry-scan-ms:1000}")
    private long scanMillis;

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
        voucherExecutor.execute(() -> {
            try {
                allocate(event);
            } catch (RuntimeException ex) {
                log.warn("候补分配未完成，保留排队位置 voucherId={}", event.voucherId(), ex);
                subscriptions.retryLater(event.voucherId());
            }
        });
    }

    @Override
    public String topic() {
        return subscriptions.retryKey();
    }

    @Override
    public long scanMillis() {
        return scanMillis;
    }

    @Override
    public void execute(String content) {
        long id;
        try {
            id = Long.parseLong(content);
        } catch (NumberFormatException ex) {
            log.warn("忽略无法解析的候补重试任务");
            return;
        }
        if (id <= 0) {
            log.warn("忽略无效的候补券号 voucherId={}", id);
            return;
        }
        // 由本主题的工作线程同步执行，不能仅在提交线程池后就确认任务。
        allocate(new StockReleased(id, null, 100));
    }

    private void allocate(StockReleased event) {
        int batch = Math.min(100, event.quantity());
        for (int i = 0; i < batch; i++) {
            if (!orders.autoIssueVoucherToEarliestSubscriber(event.voucherId(), event.excludeUserId())) {
                return;
            }
        }
        if (batch == 100) {
            subscriptions.retryLater(event.voucherId());
        }
    }
}
