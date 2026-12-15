package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.service.IFollowService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 关注关系与共同关注查询
 * @author:FengXiyan
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/follow")
public class FollowController {
    private final IFollowService followService;

    @PutMapping("/{id}/{isFollow}")
    public Result<Void> follow(@PathVariable("id") Long id, @PathVariable("isFollow") Boolean isFollow) {
        return followService.follow(id, isFollow);
    }

    @GetMapping("/or/not/{id}")
    public Result<Boolean> isFollow(@PathVariable("id") Long id) {
        return followService.isFollow(id);
    }

    @GetMapping("/common/{id}")
    public Result<List<UserDTO>> followCommons(@PathVariable("id") Long id) {
        return followService.followCommons(id);
    }
}
