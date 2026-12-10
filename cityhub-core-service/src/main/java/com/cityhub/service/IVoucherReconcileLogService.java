package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.VoucherReconcileLogDto;
import com.cityhub.entity.VoucherReconcileLog;

/**
 * @program:CityHub-Life重构版
 * @description: 对账日志 接口
 * @author:FengXiyan
 **/
public interface IVoucherReconcileLogService extends IService<VoucherReconcileLog> {
    
    
    boolean saveReconcileLog(VoucherReconcileLogDto voucherReconcileLogDto);
}