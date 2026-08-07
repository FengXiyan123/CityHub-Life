package com.cityhub.user.service.impl;

import com.cityhub.user.entity.UserInfo;
import com.cityhub.user.mapper.UserInfoMapper;
import com.cityhub.user.service.IUserInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {

}
