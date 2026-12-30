package com.daily_work_todo.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理：将参数校验异常与可预期的客户端错误转为可读的错误消息返回前端，
 * 未预期异常记录日志后返回带说明的 500，避免前端只拿到「请求失败(500)」而无法定位问题
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private Map<String, String> body(String message) {
        Map<String, String> result = new HashMap<>();
        result.put("message", message);
        return result;
    }

    private String messageOr(String message, String fallback) {
        return message == null || message.isBlank() ? fallback : message;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleIllegalArgument(IllegalArgumentException e) {
        return body(messageOr(e.getMessage(), "请求参数不合法"));
    }

    /**
     * 多步写事务内的步骤失败：事务已整体回滚，返回 409 并带上可读原因
     */
    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleIllegalState(IllegalStateException e) {
        return body(messageOr(e.getMessage(), "操作未完成，数据已回滚，请刷新后重试"));
    }

    /**
     * 数据库约束冲突（字段超长、唯一键冲突、非空缺失等）：属于可预期的用户输入错误，
     * 统一转为 400 并返回可读提示，避免以 500 无消息暴露。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleDataIntegrityViolation(DataIntegrityViolationException e) {
        log.warn("数据写入违反数据库约束", e);
        return body("数据保存失败：字段超长、违反唯一约束或缺少必填项");
    }

    /**
     * 请求体不是合法 JSON 或字段类型无法反序列化
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleMessageNotReadable(HttpMessageNotReadableException e) {
        return body("请求体格式错误，请检查提交的 JSON 内容与字段类型");
    }

    /**
     * 路径变量/查询参数类型不匹配（如把非数字传给数值参数）
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return body("参数「" + e.getName() + "」格式不正确");
    }

    /**
     * 缺少必填的查询参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleMissingParameter(MissingServletRequestParameterException e) {
        return body("缺少必填参数「" + e.getParameterName() + "」");
    }

    /**
     * 其余请求绑定失败（缺少请求头、类型转换等）
     */
    @ExceptionHandler(ServletRequestBindingException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleRequestBinding(ServletRequestBindingException e) {
        return body("请求参数缺失或格式不正确");
    }

    /**
     * 请求方法不匹配（如对只支持 GET 的接口发 POST）
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public Map<String, String> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return body("不支持的请求方法：" + e.getMethod());
    }

    /**
     * 查询对象绑定失败（如 page=abc 无法转为数值），取首个出错字段给出提示
     */
    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBind(BindException e) {
        if (e.getFieldErrors().isEmpty()) {
            return body("请求参数格式不正确");
        }
        return body("参数「" + e.getFieldErrors().get(0).getField() + "」格式不正确");
    }

    /**
     * 业务代码主动抛出的状态异常（如按 id 查询不到任务抛 404）：
     * 保留其状态码并以统一 `{"message": ...}` 结构返回原因，不被兜底的 500 覆盖
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(body(messageOr(e.getReason(), "请求的资源不存在")));
    }

    /**
     * 兜底：未预期的运行时异常记录完整堆栈，向前端返回可读提示，
     * 不再依赖 Spring Boot 默认的无消息 500 响应
     */
    @ExceptionHandler(RuntimeException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> handleUnexpected(RuntimeException e) {
        log.error("未处理的运行时异常", e);
        return body("服务器内部错误，操作未能完成，请稍后重试；如持续出现请查看后端日志");
    }
}
