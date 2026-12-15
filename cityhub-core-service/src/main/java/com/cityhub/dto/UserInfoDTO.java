package com.cityhub.dto;

import com.cityhub.entity.UserInfo;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

/**
 * @program:CityHub-Life重构版
 * @description: 个人主页资料，性别、生日和积分仅本人可见
 * @author:FengXiyan
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserInfoDTO(Long userId, String city, String introduce, Integer fans, Integer followee,
                          Integer level, Boolean gender, LocalDate birthday, Integer credits) {

    public static UserInfoDTO from(UserInfo info, boolean self) {
        return new UserInfoDTO(info.getUserId(), info.getCity(), info.getIntroduce(), info.getFans(),
                info.getFollowee(), info.getLevel(), self ? info.getGender() : null,
                self ? info.getBirthday() : null, self ? info.getCredits() : null);
    }
}
