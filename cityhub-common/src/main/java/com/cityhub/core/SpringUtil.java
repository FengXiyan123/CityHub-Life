package com.cityhub.core;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import static com.cityhub.constant.Constant.DEFAULT_PREFIX_DISTINCTION_NAME;
import static com.cityhub.constant.Constant.PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: spring工具
 * @author:FengXiyan
 **/
public class SpringUtil implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    
    private static ConfigurableApplicationContext configurableApplicationContext;
    
    
    public static String getPrefixDistinctionName(){
        return configurableApplicationContext.getEnvironment().getProperty(PREFIX_DISTINCTION_NAME,
                DEFAULT_PREFIX_DISTINCTION_NAME);
    }
    
    @Override
    public void initialize(final ConfigurableApplicationContext applicationContext) {
        configurableApplicationContext = applicationContext;
    }
}
