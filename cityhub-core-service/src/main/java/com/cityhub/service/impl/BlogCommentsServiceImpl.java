package com.cityhub.service.impl;

import com.cityhub.entity.BlogComments;
import com.cityhub.mapper.BlogCommentsMapper;
import com.cityhub.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 博客评论接口实现
 * @author:FengXiyan
 **/
@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

}
