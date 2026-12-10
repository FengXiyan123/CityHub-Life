package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.entity.RollbackFailureLog;
import com.cityhub.mapper.RollbackFailureLogMapper;
import com.cityhub.service.IRollbackFailureLogService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 回滚失败日志 接口实现
 * @author:FengXiyan
 **/
@Service
public class RollbackFailureLogServiceImpl extends ServiceImpl<RollbackFailureLogMapper, RollbackFailureLog>
        implements IRollbackFailureLogService {
}