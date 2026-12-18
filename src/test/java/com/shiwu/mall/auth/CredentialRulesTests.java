package com.shiwu.mall.auth;

import com.shiwu.mall.common.security.CredentialRules;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证用户名规范化与 BCrypt 字节安全边界
 */
class CredentialRulesTests {

    /**
     * 保留规范化后唯一用户名语义
     */
    @Test
    void usernamesAreTrimmedLowercaseAndAsciiBounded() {
        assertThat(CredentialRules.normalize("  User.Name_1  ")).isEqualTo("user.name_1");
        assertThat(CredentialRules.usernameValid("  User.Name_1  ")).isTrue();
        assertThat(CredentialRules.usernameValid("abc")).isFalse();
        assertThat(CredentialRules.usernameValid("中文账号")).isFalse();
        assertThat(CredentialRules.usernameValid("x".repeat(33))).isFalse();
    }

    /**
     * 同时拒绝过短密码和 Unicode 导致的字节越界
     */
    @Test
    void passwordRulesPreserveTheFullBcryptInput() {
        assertThat(CredentialRules.passwordValid(null)).isFalse();
        assertThat(CredentialRules.passwordValid("x".repeat(5))).isFalse();
        assertThat(CredentialRules.passwordValid("x".repeat(6))).isTrue();
        assertThat(CredentialRules.passwordValid("x".repeat(9))).isTrue();
        assertThat(CredentialRules.passwordValid("x".repeat(64))).isTrue();
        assertThat(CredentialRules.passwordValid("x".repeat(65))).isFalse();
        assertThat(CredentialRules.passwordValid("密".repeat(24))).isTrue();
        assertThat(CredentialRules.passwordValid("密".repeat(25))).isFalse();
        assertThat(CredentialRules.passwordValid("😀".repeat(5))).isFalse();
        assertThat(CredentialRules.passwordValid("😀".repeat(6))).isTrue();
        assertThat(CredentialRules.passwordValid("😀".repeat(18))).isTrue();
        assertThat(CredentialRules.passwordValid("😀".repeat(19))).isFalse();
    }
}
