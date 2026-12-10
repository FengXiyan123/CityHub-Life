package com.cityhub.utils;

import com.cityhub.dto.UserDTO;

/**
 * @program:CityHub-Life重构版
 * @description: 用户持有器
 * @author:FengXiyan
 **/
public class UserHolder {
    private static final ThreadLocal<UserDTO> TL = new ThreadLocal<>();

    public static void saveUser(UserDTO user){
        TL.set(user);
    }

    public static UserDTO getUser(){
        return TL.get();
    }

    public static void removeUser(){
        TL.remove();
    }
}
