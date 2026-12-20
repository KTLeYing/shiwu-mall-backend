package com.shiwu.mall.admin.audit.entity;

import java.time.Instant;

import lombok.Data;

/**
 * 映射后台操作审计日志表
 */
@Data
public class AdminAuditLog {

    /**
     * 审计记录ID
     */
    private Long id;

    /**
     * 操作人ID
     */
    private String operatorId;

    /**
     * 操作人用户名
     */
    private String operatorUsername;

    /**
     * 操作人角色编码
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
    private Integer resultCode;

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

    /**
     * 创建时间
     */
    private Instant createTime;

    /**
     * 更新时间
     */
    private Instant updateTime;

    /**
     * 创建人
     */
    private String createBy;

    /**
     * 更新人
     */
    private String updateBy;
}
