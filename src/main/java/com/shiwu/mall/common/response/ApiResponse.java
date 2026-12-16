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

    private int code;

    private String message;

    private T data;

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
