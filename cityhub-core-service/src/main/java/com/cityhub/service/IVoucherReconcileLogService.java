package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.VoucherReconcileLogDto;
import com.cityhub.entity.VoucherReconcileLog;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;

/**
 * @program:CityHub-Life重构版
 * @description: 对账日志 接口
 * @author:FengXiyan
 **/
public interface IVoucherReconcileLogService extends IService<VoucherReconcileLog> {
    
    
    boolean saveReconcileLog(VoucherReconcileLogDto voucherReconcileLogDto);

    void saveReconcileLog(LogType type, BusinessType result, String detail, Long traceId,
                          MessageExtend<SeckillVoucherMessage> message);
}
