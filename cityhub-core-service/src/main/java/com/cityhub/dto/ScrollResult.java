package com.cityhub.dto;

import lombok.Data;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 滚动-结果
 * @author:FengXiyan
 **/
@Data
public class ScrollResult {
    private List<?> list;
    private Long minTime;
    private Integer offset;
}
