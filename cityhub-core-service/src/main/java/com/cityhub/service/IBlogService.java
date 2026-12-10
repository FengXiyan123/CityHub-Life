package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @program:CityHub-Life重构版
 * @description: 博客接口
 * @author:FengXiyan
 **/
public interface IBlogService extends IService<Blog> {

    Result queryHotBlog(Integer current);

    Result queryBlogById(Long id);

    Result likeBlog(Long id);

    Result queryBlogLikes(Long id);

    Result saveBlog(Blog blog);

    Result queryBlogOfFollow(Long max, Integer offset);

}
