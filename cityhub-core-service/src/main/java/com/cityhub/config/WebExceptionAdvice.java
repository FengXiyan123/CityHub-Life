package com.cityhub.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.Result;
import com.cityhub.exception.ArgumentError;
import com.cityhub.exception.CityHubFrameException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;
import java.util.stream.Collectors;

/**
 * @program:CityHub-Life重构版
 * @description: 异常处理器
 * @author:FengXiyan
 **/
@Slf4j
@RestControllerAdvice
public class WebExceptionAdvice {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> uploadTooLarge() {
        return Result.fail("图片大小不能超过 5 MB");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public Result<Void> missingFile() {
        return Result.fail("请选择需要上传的文件");
    }
    
    /**
     * 业务异常
     * */
    @ExceptionHandler(value = CityHubFrameException.class)
    public Result<String> toolkitExceptionHandler(HttpServletRequest request, CityHubFrameException cityHubFrameException) {
        // 秒杀请求的查询参数包含一次性令牌。业务拒绝不打印请求参数和异常堆栈。
        log.debug("业务拒绝 method={} path={} code={}", request.getMethod(), request.getRequestURI(),
                cityHubFrameException.getCode());
        return Result.fail(cityHubFrameException.getMessage());
    }
    /**
     * 参数验证异常
     */
    @SneakyThrows
    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public Result<List<ArgumentError>> validExceptionHandler(HttpServletRequest request, MethodArgumentNotValidException ex) {
        log.warn("参数验证失败 method={} path={}", request.getMethod(), request.getRequestURI());
        BindingResult bindingResult = ex.getBindingResult();
        List<ArgumentError> argumentErrorList =
                bindingResult.getFieldErrors()
                        .stream()
                        .map(fieldError -> {
                            ArgumentError argumentError = new ArgumentError();
                            argumentError.setArgumentName(fieldError.getField());
                            argumentError.setMessage(fieldError.getDefaultMessage());
                            return argumentError;
                        }).collect(Collectors.toList());
        return Result.fail(argumentErrorList);
    }
    
    /**
     * 拦截未捕获异常
     */
    @ExceptionHandler(value = Throwable.class)
    public Result<String> defaultErrorHandler(HttpServletRequest request, Throwable throwable) {
        log.error("全局异常 method={} path={}", request.getMethod(), request.getRequestURI(), throwable);
        return Result.fail();
    }
    
}
