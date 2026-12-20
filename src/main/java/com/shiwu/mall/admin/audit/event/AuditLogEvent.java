package com.shiwu.mall.admin.audit.event;

import lombok.Data;

/**
 * 表示一次后台业务操作的审计事件
 */
@Data
public class AuditLogEvent {

    /**
     * 操作人ID
     */
    private String operatorId;

    /**
     * 操作人用户名
     */
    private String operatorUsername;

    /**
     * 操作人角色编码，逗号分隔
     */
    private String operatorRoleCodes;

    /**
     * 业务模块
     */
    private String module;

    /**
     * 操作动作
     */
    private String action;

    /**
     * 操作目标类型
     */
    private String targetType;

    /**
     * 操作目标ID
     */
    private String targetId;

    /**
     * 操作摘要
     */
    private String operationSummary;

    /**
     * 脱敏后的请求数据
     */
    private String requestData;

    /**
     * 业务结果码
     */
    private int resultCode;

    /**
     * 结果说明
     */
    private String resultMessage;

    /**
     * 请求编号
     */
    private String requestId;

    /**
     * 请求路径
     */
    private String uri;

    /**
     * 客户端IP
     */
    private String clientIp;
}
