package com.shiwu.mall.admin.audit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;

/**
 * 标记需要记录后台操作审计的方法
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditOperation {

    /**
     * 业务模块名称
     */
    AdminModuleEnum module();

    /**
     * 操作动作名称
     */
    AdminAuditActionEnum action();

    /**
     * 操作目标类型
     */
    AdminAuditTargetEnum targetType();

    /**
     * 目标ID字段名称，空值表示没有直接目标ID
     */
    String targetIdField() default "";

    /**
     * 操作摘要
     */
    String summary();

    /**
     * 合并保存接口按请求目标 ID 判断新增或修改，新增 ID 从返回值补齐
     */
    boolean resolveSaveAction() default false;
}
