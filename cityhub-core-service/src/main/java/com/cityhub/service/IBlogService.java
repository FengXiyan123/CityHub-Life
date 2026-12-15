package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.dto.ScrollResult;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 博客接口
 * @author:FengXiyan
 **/
public interface IBlogService extends IService<Blog> {

    Result<List<Blog>> queryHotBlog(Integer current);

    Result<List<Blog>> queryBlogByUserId(Long userId, Integer current);

    Result<Blog> queryBlogById(Long id);

    Result<Void> likeBlog(Long id);

    Result<List<UserDTO>> queryBlogLikes(Long id);

    Result<Long> saveBlog(Blog blog);

    Result<ScrollResult> queryBlogOfFollow(Long max, Integer offset);

}
