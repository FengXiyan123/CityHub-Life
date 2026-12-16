package com.cityhub.lockinfo;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.util.Assert;

import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @program:CityHub-Life重构版
 * @description: 统一手动加锁和方法注解的锁名，只有注解中声明的表达式参与解析
 * @author:FengXiyan
 */
public class LockInfoHandle {
    private final String prefix;
    private final DefaultParameterNameDiscoverer names = new DefaultParameterNameDiscoverer();
    private final SpelExpressionParser parser = new SpelExpressionParser();
    private final ConcurrentHashMap<String, Expression> expressions = new ConcurrentHashMap<>();

    public LockInfoHandle(String prefix) {
        this.prefix = prefix;
    }

    public String simpleGetLockName(String name, String... keys) {
        Assert.hasText(name, "锁名不能为空");
        StringBuilder result = new StringBuilder(prefix).append(':').append(name);
        for (String key : keys) {
            Assert.hasText(key, "锁的业务键不能为空");
            if (result.charAt(result.length() - 1) != ':') {
                result.append(':');
            }
            result.append(key);
        }
        return result.toString();
    }

    public String getLockName(JoinPoint point, String name, String[] keys) {
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        Method target = AopUtils.getMostSpecificMethod(method, point.getTarget().getClass());
        var context = new MethodBasedEvaluationContext(null, target, point.getArgs(), names);
        String[] values = new String[keys.length];
        for (int i = 0; i < keys.length; i++) {
            Expression expression = expressions.computeIfAbsent(keys[i], parser::parseExpression);
            values[i] = expression.getValue(context, String.class);
        }
        return simpleGetLockName(name, values);
    }
}
