package com.cityhub.cache;

import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.ShopMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_SHOP;
import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_VOUCHER;

/**
 * @program:CityHub-Life重构版
 * @description: 将商铺和秒杀券 ID 分页预热到独立的共享过滤器
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BloomFilterInitializer implements ApplicationRunner {
    private final ShopMapper shops;
    private final SeckillVoucherMapper vouchers;
    private final BloomFilterHandlerFactory filters;

    @Override
    public void run(ApplicationArguments args) {
        try {
            filters.get(BLOOM_FILTER_HANDLER_SHOP).warmup(shops::idsAfter);
        } catch (RuntimeException ex) {
            log.error("商铺过滤器预热失败，暂时依赖空值缓存防穿透", ex);
        }
        try {
            filters.get(BLOOM_FILTER_HANDLER_VOUCHER)
                    .warmup(vouchers::idsAfter, SeckillVoucher::getId, SeckillVoucher::getVoucherId);
        } catch (RuntimeException ex) {
            log.error("秒杀券过滤器预热失败，暂时依赖空值缓存防穿透", ex);
        }
    }
}
