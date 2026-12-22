package com.shiwu.mall.admin.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 返回后台操作审计日志
 */
@Data
public class AuditLogVO {

    /**
     * 审计记录ID
     */
    private String id;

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
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
