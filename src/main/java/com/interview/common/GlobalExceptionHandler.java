package com.interview.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：把各类异常收敛成统一返回体。
 * 注意 HTTP 状态码统一返回 200，业务码放在 body 的 code 里——
 * 前端只需要判断 code，不用同时应付两套状态。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        log.warn("业务异常 code={} msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** @RequestBody + @Valid 校验失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        return Result.fail(ErrorCode.PARAM_ERROR, firstError(e.getBindingResult().getFieldError()));
    }

    /** 表单/查询参数校验失败 */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        return Result.fail(ErrorCode.PARAM_ERROR, firstError(e.getBindingResult().getFieldError()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return Result.fail(ErrorCode.PARAM_ERROR, "缺少参数：" + e.getParameterName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException e) {
        return Result.fail(ErrorCode.PARAM_ERROR, "请求体格式错误");
    }

    /** 路径不存在：Spring Boot 3 对未匹配的路径抛这个，不处理会被兜底成 500 */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNoResource(NoResourceFoundException e) {
        return Result.fail(ErrorCode.NOT_FOUND, "接口不存在：" + e.getResourcePath());
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        // 兜底：日志打全栈，返回给前端的不暴露内部细节
        log.error("未处理异常", e);
        return Result.fail(ErrorCode.SERVER_ERROR, "服务异常，请稍后再试");
    }

    private String firstError(FieldError fieldError) {
        return fieldError == null ? "参数错误" : fieldError.getField() + " " + fieldError.getDefaultMessage();
    }
}
