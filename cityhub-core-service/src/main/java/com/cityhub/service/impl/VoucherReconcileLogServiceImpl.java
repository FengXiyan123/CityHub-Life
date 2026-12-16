package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.VoucherReconcileLogDto;
import com.cityhub.entity.VoucherReconcileLog;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.enums.ReconciliationStatus;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;
import com.cityhub.mapper.VoucherReconcileLogMapper;
import com.cityhub.service.IVoucherReconcileLogService;
import com.cityhub.toolkit.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;
import org.springframework.transaction.annotation.Transactional;

/**
 * @program:CityHub-Life重构版
 * @description: 对账日志 接口实现
 * @author:FengXiyan
 **/
@Service
@RequiredArgsConstructor
public class VoucherReconcileLogServiceImpl extends ServiceImpl<VoucherReconcileLogMapper, VoucherReconcileLog>
        implements IVoucherReconcileLogService {
    private final SnowflakeIdGenerator idGenerator;
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveReconcileLog(VoucherReconcileLogDto voucherReconcileLogDto) {
        VoucherReconcileLog row = new VoucherReconcileLog();
        BeanUtils.copyProperties(voucherReconcileLogDto, row);
        row.setId(idGenerator.nextId()).setReconciliationStatus(ReconciliationStatus.PENDING.getCode());
        return save(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveReconcileLog(LogType type, BusinessType result, String detail, Long traceId,
                                 MessageExtend<SeckillVoucherMessage> message) {
        SeckillVoucherMessage body = message.getMessageBody();
        // 恢复流水描述预扣的逆操作，不能把原扣减量的方向直接照搬。
        boolean restore = type == LogType.RESTORE;
        VoucherReconcileLogDto dto = new VoucherReconcileLogDto()
                .setOrderId(body.orderId()).setUserId(body.userId()).setVoucherId(body.voucherId())
                .setMessageId(message.getUuid()).setTraceId(traceId)
                .setBusinessType(result.getCode()).setLogType(type.getCode()).setDetail(detail)
                .setBeforeQty(restore ? body.afterQty() : body.beforeQty())
                .setChangeQty(body.changeQty())
                .setAfterQty(restore ? body.beforeQty() : body.afterQty());
        if (!saveReconcileLog(dto)) {
            throw new CityHubFrameException("保存秒杀对账日志失败");
        }
    }
}
