package com.shiwu.mall.common.security;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * 使用固定业务域进行密码认证
 */
public class RealmAuthenticationProvider implements AuthenticationProvider {

    private final RealmAccountService accounts;

    /**
     * 注入该端独立账号服务
     */
    public RealmAuthenticationProvider(RealmAccountService accounts) {
        this.accounts = accounts;
    }

    /**
     * 仅由本端服务加载身份和权限
     */
    @Override
    public Authentication authenticate(Authentication authentication) {
        SessionPrincipal principal = accounts.authenticate(authentication.getName(),
                String.valueOf(authentication.getCredentials()));
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                principal.getPermissionCodes().stream().map(SimpleGrantedAuthority::new).toList());
    }

    /**
     * 支持用户名密码凭证
     */
    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
