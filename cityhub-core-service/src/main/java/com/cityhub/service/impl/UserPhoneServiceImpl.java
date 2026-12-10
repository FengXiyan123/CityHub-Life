package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.entity.UserPhone;
import com.cityhub.mapper.UserPhoneMapper;
import com.cityhub.service.IUserPhoneService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 用户手机 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class UserPhoneServiceImpl extends ServiceImpl<UserPhoneMapper, UserPhone> implements IUserPhoneService {
    
}
