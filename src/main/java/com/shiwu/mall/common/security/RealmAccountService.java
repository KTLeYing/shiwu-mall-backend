package com.shiwu.mall.common.security;

/**
 * 声明各身份域提供的认证与实时有效性检查
 */
public interface RealmAccountService {

    /**
     * 返回固定身份域
     */
    String realm();

    /**
     * 校验凭证并返回不含密码的身份
     */
    SessionPrincipal authenticate(String username, String password);

    /**
     * 检查账号状态和权限版本
     */
    boolean isCurrent(SessionPrincipal principal);
}
