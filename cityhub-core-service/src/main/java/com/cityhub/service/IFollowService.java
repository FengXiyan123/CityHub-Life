package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 关注接口
 * @author:FengXiyan
 **/
public interface IFollowService extends IService<Follow> {

    Result<Void> follow(Long followUserId, Boolean isFollow);

    Result<Boolean> isFollow(Long followUserId);

    Result<List<UserDTO>> followCommons(Long id);
}
