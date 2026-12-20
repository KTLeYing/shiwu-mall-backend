package com.shiwu.mall.admin.exception;

import com.shiwu.mall.common.exception.ErrorCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 维护管理员模块独立业务错误码
 */
@Getter
@AllArgsConstructor
public enum AdminErrorCode implements ErrorCode {

    LOGIN_FAILED(30000, "账号或密码错误"),
    ACCOUNT_NOT_FOUND(30001, "管理员账号不存在"),
    LOGIN_TOO_FREQUENT(30002, "登录过于频繁，请稍后重试"),
    LAST_SUPER_ADMIN(30003, "至少保留一个可用超级管理员"),
    SELF_DISABLE_NOT_ALLOWED(30004, "不能禁用当前登录账号"),
    BUILT_IN_SUPER_PERMISSION_PROTECTED(30005, "不能撤销内置超级管理员权限"),
    ROLE_NOT_FOUND(30006, "角色不存在"),
    PERMISSION_NOT_FOUND(30007, "权限不存在"),
    MENU_NOT_FOUND(30008, "菜单不存在"),
    BUILT_IN_ROLE_PROTECTED(30009, "内置角色仅允许调整名称、状态和排序"),
    MENU_PARENT_INVALID(30010, "父菜单不存在或不能形成菜单层级"),
    ROLE_IN_USE(30011, "角色仍被管理员使用，不能删除"),
    PERMISSION_IN_USE(30012, "权限仍被角色或菜单使用，不能删除"),
    SUPER_ADMIN_REQUIRED(30013, "只有超级管理员可以执行此操作"),
    ADMIN_USERNAME_EXISTS(30014, "管理员用户名已被使用"),
    ROLE_ASSIGNMENT_INVALID(30015, "管理员角色授权无效"),
    SELF_ROLE_CHANGE_NOT_ALLOWED(30016, "不能修改当前登录账号的角色"),
    ROLE_CODE_EXISTS(30017, "角色编码已存在"),
    PERMISSION_CODE_EXISTS(30018, "权限编码已存在"),
    MENU_ROUTE_EXISTS(30019, "菜单路由名称已存在"),
    MENU_CONFIGURATION_INVALID(30020, "页面菜单必须填写路由路径，有子菜单的目录不能改为页面");

    private final int code;

    private final String message;
}
