package com.shiwu.mall.common.exception;

/**
 * 定义各业务模块共同遵循的错误码接口
 */
public interface ErrorCode {

    /**
     * 获取整数错误码，非零表示失败
     */
    int getCode();

    /**
     * 获取可展示给调用方的错误描述
     */
    String getMessage();
}
