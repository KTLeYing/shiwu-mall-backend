package com.shiwu.mall.common.exception;

import java.util.Comparator;
import java.util.List;

import com.shiwu.mall.common.dto.vo.FieldViolationVO;
import com.shiwu.mall.common.dto.vo.ValidationErrorVO;
import com.shiwu.mall.common.response.ApiResponse;
import com.shiwu.mall.common.security.SecurityAuditLogger;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 统一处理业务异常、参数校验及系统异常
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /**
     * 保留方法授权失败的安全边界
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(
            AccessDeniedException exception, HttpServletRequest request) {
        SecurityAuditLogger.denied(request);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.failure(CommonErrorCode.FORBIDDEN,
                null, RequestIdFilter.getRequestId(request)));
    }

    /**
     * 依赖故障不降级为密码错误或匿名放行
     */
    @ExceptionHandler(DataAccessException.class)
    public ApiResponse<Void> handleDependencyFailure(
            DataAccessException exception, HttpServletRequest request) {
        log.error("[系统异常处理]认证数据依赖不可用, path={}", request.getRequestURI(), exception);
        return ApiResponse.failure(CommonErrorCode.INTERNAL_ERROR, null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 返回模块业务错误码
     */
    @ExceptionHandler(BusinessException.class)
    public ApiResponse<Void> handleBusiness(BusinessException exception, HttpServletRequest request) {
        ErrorCode code = exception.getErrorCode();
        log.warn("[业务异常处理]业务规则校验失败, code={}, method={}, path={}",
                code.getCode(), request.getMethod(), request.getRequestURI());
        return ApiResponse.failure(code, null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 转换直接触发的 Bean Validation 校验异常
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception,
                                                            WebRequest request) {
        List<FieldViolationVO> fieldViolationVOs = exception.getConstraintViolations().stream()
                .map(violation -> new FieldViolationVO(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return validationResponse(fieldViolationVOs, new HttpHeaders(), request);
    }

    /**
     * 记录未知异常的服务端堆栈，并返回 -1 服务端异常码
     */
    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("[系统异常处理]请求处理失败, method={}, path={}",
                request.getMethod(), request.getRequestURI(), exception);
        return ApiResponse.failure(CommonErrorCode.INTERNAL_ERROR, null, RequestIdFilter.getRequestId(request));
    }

    /**
     * 提取请求体中的字段校验错误，不返回原始值
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolationVO> fieldViolationVOs = exception.getBindingResult().getAllErrors().stream()
                .map(error -> {
                    String field = error instanceof FieldError fieldError ? fieldError.getField() : "request";
                    String message = error instanceof FieldError fieldError && fieldError.isBindingFailure()
                            ? "参数格式无效" : error.getDefaultMessage() == null ? "参数不合法" : error.getDefaultMessage();
                    return new FieldViolationVO(field, message);
                }).toList();
        return validationResponse(fieldViolationVOs, headers, request);
    }

    /**
     * 区分请求参数校验与服务端返回值校验
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception.isForReturnValue()) {
            return handleExceptionInternal(exception, null, headers, status, request);
        }
        List<FieldViolationVO> fieldViolationVOs = exception.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream().map(error -> {
                    String name = result.getMethodParameter().getParameterName();
                    String message = error.getDefaultMessage() == null ? "参数不合法" : error.getDefaultMessage();
                    return new FieldViolationVO(name == null ? "request" : name, message);
                })).toList();
        return validationResponse(fieldViolationVOs, headers, request);
    }

    /**
     * 统一框架异常响应，保留 4xx 框架状态并将 5xx 系统异常归一为 HTTP 200
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        if (status.is5xxServerError()) {
            log.error("[框架异常处理]框架处理失败, status={}, method={}, path={}",
                    status.value(), servletRequest.getMethod(), servletRequest.getRequestURI(), exception);
        } else {
            log.warn("[框架异常处理]请求不符合接口约定, status={}, method={}, path={}",
                    status.value(), servletRequest.getMethod(), servletRequest.getRequestURI());
        }
        ErrorCode code = status.is5xxServerError() ? CommonErrorCode.INTERNAL_ERROR : CommonErrorCode.REQUEST_ERROR;
        return errorResponse(code, null, headers, status.is5xxServerError() ? HttpStatus.OK : status, request);
    }

    /**
     * 对字段错误去重排序，并返回统一校验响应
     */
    private ResponseEntity<Object> validationResponse(List<FieldViolationVO> fieldViolationVOs,
                                                       HttpHeaders headers, WebRequest request) {
        List<FieldViolationVO> sortedFieldViolationVOs = fieldViolationVOs.stream().distinct()
                .sorted(Comparator.comparing(FieldViolationVO::getField).thenComparing(FieldViolationVO::getMessage))
                .toList();
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        log.warn("[参数校验处理]请求参数校验失败, method={}, path={}, fields={}",
                servletRequest.getMethod(), servletRequest.getRequestURI(),
                sortedFieldViolationVOs.stream().map(FieldViolationVO::getField).toList());
        return errorResponse(CommonErrorCode.VALIDATION_ERROR, new ValidationErrorVO(sortedFieldViolationVOs),
                headers, HttpStatus.BAD_REQUEST, request);
    }

    /**
     * 组装标准 JSON 错误响应
     */
    private ResponseEntity<Object> errorResponse(ErrorCode code, Object data, HttpHeaders headers,
                                                 HttpStatusCode status, WebRequest request) {
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.addAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(ApiResponse.failure(code, data, RequestIdFilter.getRequestId(servletRequest)),
                responseHeaders, status);
    }
}
