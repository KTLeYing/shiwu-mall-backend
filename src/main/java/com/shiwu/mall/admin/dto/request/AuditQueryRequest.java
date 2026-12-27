package com.shiwu.mall.admin.dto.request;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收后台审计日志查询条件
 */
@Data
public class AuditQueryRequest {

    /**
     * 页码
     */
    @Min(value = 1, message = "页码必须大于0")
    private int page = 1;

    /**
     * 每页数量
     */
    @Min(value = 1, message = "每页数量必须大于0")
    @Max(value = 100, message = "每页数量不能超过100")
    private int pageSize = 20;

    /**
     * 业务模块
     */
    @Size(max = 32, message = "模块名称最多32个字符")
    private String module;

    /**
     * 操作动作
     */
    @Size(max = 64, message = "操作动作最多64个字符")
    private String action;

    /**
     * 多选操作动作编码
     */
    private List<@Size(max = 64, message = "操作动作最多64个字符") String> actions = List.of();

    /**
     * 操作人用户名
     */
    @Size(max = 32, message = "用户名最多32个字符")
    private String operatorUsername;

    /**
     * 请求路径，按字面内容包含匹配
     */
    @Size(max = 256, message = "请求路径最多256个字符")
    private String uri;
}
