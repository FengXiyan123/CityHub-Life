package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.Result;
import com.cityhub.entity.UserInfo;
import com.cityhub.mapper.UserInfoMapper;
import com.cityhub.service.IUserInfoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @program:CityHub-Life重构版
 * @description: 用户信息 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {
    
    
    @Override
    public UserInfo getByUserId(Long userId) {
        return lambdaQuery().eq(UserInfo::getUserId, userId).one();
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> updateUserLevel(Long userId, Integer newLevel) {
        return null;
    }

}
