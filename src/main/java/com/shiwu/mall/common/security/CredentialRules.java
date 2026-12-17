package com.shiwu.mall.common.security;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 统一规范化账号和校验密码边界
 */
public final class CredentialRules {

    /**
     * 禁止创建工具类实例
     */
    private CredentialRules() {
    }

    /**
     * 规范化用户名
     */
    public static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 校验用户名格式
     */
    public static boolean usernameValid(String username) {
        return normalize(username).matches("[a-z0-9._-]{4,32}");
    }

    /**
     * 校验字符数量和 BCrypt 字节边界
     */
    public static boolean passwordValid(String password) {
        if (password == null) {
            return false;
        }
        int length = password.codePointCount(0, password.length());
        return length >= 10 && length <= 64 && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
