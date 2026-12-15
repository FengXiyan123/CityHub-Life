package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.dto.ScrollResult;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.Blog;
import com.cityhub.service.IBlogService;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 探店笔记、作者主页及点赞排行
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/blog")
@RequiredArgsConstructor
public class BlogController {
    private final IBlogService blogService;

    @PostMapping
    public Result<Long> saveBlog(@RequestBody Blog blog) {
        return blogService.saveBlog(blog);
    }

    @GetMapping("/hot")
    public Result<List<Blog>> queryHotBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryHotBlog(current);
    }

    @GetMapping("/{id}")
    public Result<Blog> queryBlogById(@PathVariable("id") Long id) {
        return blogService.queryBlogById(id);
    }

    @GetMapping("/of/me")
    public Result<List<Blog>> queryMyBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryBlogByUserId(UserHolder.getUser().getId(), current);
    }

    @GetMapping("/of/follow")
    public Result<ScrollResult> queryBlogOfFollow(@RequestParam("lastId") Long max,
                                                 @RequestParam(value = "offset", defaultValue = "0") Integer offset) {
        return blogService.queryBlogOfFollow(max, offset);
    }

    @GetMapping("/of/user")
    public Result<List<Blog>> queryBlogByUserId(@RequestParam("id") Long userId,
                                                @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryBlogByUserId(userId, current);
    }

    @PutMapping("/like/{id}")
    public Result<Void> likeBlog(@PathVariable("id") Long id) {
        return blogService.likeBlog(id);
    }

    @GetMapping("/likes/{id}")
    public Result<List<UserDTO>> queryBlogLikes(@PathVariable("id") Long id) {
        return blogService.queryBlogLikes(id);
    }
}
