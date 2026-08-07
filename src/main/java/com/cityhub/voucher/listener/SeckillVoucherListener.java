package com.cityhub.voucher.listener;

import cn.hutool.json.JSONUtil;
import com.cityhub.voucher.entity.VoucherOrder;
import com.cityhub.voucher.service.impl.SeckillVoucherServiceImpl;
import com.cityhub.voucher.service.impl.VoucherOrderServiceImpl;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeckillVoucherListener {

    @Resource
    SeckillVoucherServiceImpl seckillVoucherService;
    @Resource
    VoucherOrderServiceImpl voucherOrderService;
    /**
     * sheng  消费者1
     * @param message
     * @param channel
     * @throws Exception
     */
    @RabbitListener(queues = "QA")
    public void receivedA(Message message, Channel channel)throws Exception{
        String msg=new String(message.getBody());
        log.info("正常队列:");
        VoucherOrder voucherOrder = JSONUtil.toBean(msg, VoucherOrder.class);
        log.info(voucherOrder.toString());
        handleSeckillOrder(voucherOrder);
    }

    /**
     * sheng  消费者2（死信队列兜底）
     * @param message
     * @throws Exception
     */
    @RabbitListener(queues = "QD")
    public void receivedD(Message message)throws Exception{
        log.info("死信队列:");
        String msg=new String(message.getBody());
        VoucherOrder voucherOrder = JSONUtil.toBean(msg, VoucherOrder.class);
        log.info(voucherOrder.toString());
        handleSeckillOrder(voucherOrder);
    }

    /**
     * 幂等处理秒杀订单：先查是否已存在，避免重复消费导致重复写入
     */
    private void handleSeckillOrder(VoucherOrder voucherOrder) {
        // 幂等判断：订单已存在则跳过写入，只记录日志
        VoucherOrder existing = voucherOrderService.getById(voucherOrder.getId());
        if (existing != null) {
            log.warn("订单已存在，跳过重复处理: {}", voucherOrder.getId());
            return;
        }
        voucherOrderService.save(voucherOrder);
        Long voucherId = voucherOrder.getVoucherId();
        seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherId).gt("stock", 0)
                .update();
    }
}
