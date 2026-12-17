package com.shiwu.mall.common.response;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 定义统一接口响应，成功码为 0，非零表示失败
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    /**
     * 业务状态码，0：成功，非零：失败，-1：服务端异常
     */
    private int code;

    /**
     * 面向调用方的中文结果提示
     */
    private String message;

    /**
     * 业务响应数据，无返回内容时为 null
     */
    private T data;

    /**
     * 请求编号，用于关联响应头与服务端日志
     */
    private String requestId;

    /**
     * 创建携带业务数据的成功响应
     */
    public static <T> ApiResponse<T> success(T data, String requestId) {
        return new ApiResponse<>(0, "成功", data, requestId);
    }

    /**
     * 创建携带错误描述和可选详情的失败响应
     */
    public static <T> ApiResponse<T> failure(ErrorCode errorCode, T data, String requestId) {
        return new ApiResponse<>(errorCode.getCode(), errorCode.getMessage(), data, requestId);
    }
}
