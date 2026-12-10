package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.Result;
import com.cityhub.entity.Follow;
import com.cityhub.mapper.FollowMapper;
import com.cityhub.service.IFollowService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 关注接口实现
 * @author:FengXiyan
 **/
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {
    

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        return null;
    }

    @Override
    public Result isFollow(Long followUserId) {
        return null;
    }

    @Override
    public Result followCommons(Long id) {
        return null;
    }
}
