package com.cityhub.blog.service.impl;

import com.cityhub.blog.entity.BlogComments;
import com.cityhub.blog.mapper.BlogCommentsMapper;
import com.cityhub.blog.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

}
