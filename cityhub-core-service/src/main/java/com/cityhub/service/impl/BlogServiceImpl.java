package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.Result;
import com.cityhub.entity.Blog;
import com.cityhub.mapper.BlogMapper;
import com.cityhub.service.IBlogService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 博客接口实现
 * @author:FengXiyan
 **/
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {



    @Override
    public Result queryHotBlog(Integer current) {
       return null;
    }

    @Override
    public Result queryBlogById(Long id) {
        return null;
    }

    private void isBlogLiked(Blog blog) {
        
    }

    @Override
    public Result likeBlog(Long id) {
        return null;
    }

    @Override
    public Result queryBlogLikes(Long id) {
        return null;
    }

    @Override
    public Result saveBlog(Blog blog) {
        return null;
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        return null;
    }
}
