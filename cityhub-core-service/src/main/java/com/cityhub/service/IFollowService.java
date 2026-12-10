package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @program:CityHub-Life重构版
 * @description: 关注接口
 * @author:FengXiyan
 **/
public interface IFollowService extends IService<Follow> {

    Result follow(Long followUserId, Boolean isFollow);

    Result isFollow(Long followUserId);

    Result followCommons(Long id);
}
