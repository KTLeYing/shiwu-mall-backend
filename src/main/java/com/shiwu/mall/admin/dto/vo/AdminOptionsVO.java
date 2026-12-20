package com.shiwu.mall.admin.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 返回后台页面使用的公共枚举选项
 */
@Data
public class AdminOptionsVO {

    /**
     * 业务模块选项
     */
    private List<EnumOptionVO> modules;

    /**
     * 审计动作选项
     */
    private List<EnumOptionVO> auditActions;

    /**
     * 审计目标类型选项
     */
    private List<EnumOptionVO> auditTargets;

    /**
     * 目录和页面菜单类型选项
     */
    private List<EnumOptionVO> menuTypes;
}
