package com.shiwu.mall.common.security;

import java.util.List;
import com.shiwu.mall.common.exception.CommonErrorCode;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/**
 * 为 Admin 和 H5 建立固定身份域的独立安全链
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class ApiSecurityConfiguration {

    /**
     * 使用带算法标识的 BCrypt 十二级摘要
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", java.util.Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }

    /**
     * 使用当前端会话持久化 CSRF 随机令牌
     */
    @Bean
    public HttpSessionCsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    /**
     * 提供显式持久化的安全上下文仓库
     */
    @Bean
    public HttpSessionSecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * 构建管理端认证授权边界
     */
    @Bean
    @Order(1)
    public SecurityFilterChain adminSecurity(HttpSecurity http, List<RealmAccountService> services,
            AuthProperties properties, SecurityResponseWriter writer,
            HttpSessionCsrfTokenRepository csrf, HttpSessionSecurityContextRepository contexts) throws Exception {
        return chain(http, "ADMIN", services, properties, writer, csrf, contexts);
    }

    /**
     * 构建会员端认证授权边界
     */
    @Bean
    @Order(2)
    public SecurityFilterChain h5Security(HttpSecurity http, List<RealmAccountService> services,
            AuthProperties properties, SecurityResponseWriter writer,
            HttpSessionCsrfTokenRepository csrf, HttpSessionSecurityContextRepository contexts) throws Exception {
        return chain(http, "H5", services, properties, writer, csrf, contexts);
    }

    /**
     * 未登记请求默认拒绝且允许真实错误分派
     */
    @Bean
    @Order(3)
    public SecurityFilterChain fallbackSecurity(HttpSecurity http, SecurityResponseWriter writer) throws Exception {
        http.requestCache(cache -> cache.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS));
        http.formLogin(form -> form.disable()).httpBasic(basic -> basic.disable()).logout(logout -> logout.disable());
        http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll().anyRequest().denyAll());
        http.exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> writer.write(request, response, 401,
                        CommonErrorCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, exception) -> {
                    SecurityAuditLogger.denied(request);
                    writer.write(request, response, 403, CommonErrorCode.FORBIDDEN);
                }));
        return http.build();
    }

    /**
     * 显式登记允许访问的入口及每个业务接口权限
     */
    private SecurityFilterChain chain(HttpSecurity http, String realm, List<RealmAccountService> services,
            AuthProperties properties, SecurityResponseWriter writer, HttpSessionCsrfTokenRepository csrf,
            HttpSessionSecurityContextRepository contexts) throws Exception {
        String prefix = "ADMIN".equals(realm) ? "/api/admin" : "/api/h5";
        RealmAccountService accounts = services.stream().filter(service -> realm.equals(service.realm())).findFirst().orElseThrow();
        http.securityMatcher(prefix + "/**");
        http.authenticationProvider(new RealmAuthenticationProvider(accounts));
        http.securityContext(context -> context.securityContextRepository(contexts).requireExplicitSave(true));
        http.csrf(config -> config.csrfTokenRepository(csrf).csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler()));
        http.requestCache(cache -> cache.disable()).formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable()).logout(logout -> logout.disable());
        http.authorizeHttpRequests(auth -> {
            auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
            auth.requestMatchers(HttpMethod.GET, prefix + "/auth/csrf").permitAll();
            auth.requestMatchers(HttpMethod.POST, prefix + "/auth/login", prefix + "/auth/logout").permitAll();
            if ("H5".equals(realm)) {
                auth.requestMatchers(HttpMethod.POST, prefix + "/auth/register").permitAll();
                auth.requestMatchers(prefix + "/test/hello").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/auth/me").authenticated();
            } else {
                auth.requestMatchers(HttpMethod.GET, prefix + "/auth/me", prefix + "/auth/menus").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/workbench/summary").hasAuthority("workbench:read");
                auth.requestMatchers(HttpMethod.GET, prefix + "/account/page").hasAuthority("admin:user:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/account/change-status").hasAuthority("admin:user:status");
                auth.requestMatchers(HttpMethod.GET, prefix + "/role/list").hasAuthority("admin:role:read");
            }
            auth.anyRequest().denyAll();
        });
        http.exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                writer.write(request, response, 401, CommonErrorCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, exception) -> {
                    if (!(exception instanceof CsrfException)) {
                        SecurityAuditLogger.denied(request);
                    }
                    writer.write(request, response, 403,
                            exception instanceof CsrfException ? CommonErrorCode.CSRF_INVALID : CommonErrorCode.FORBIDDEN);
                }));
        http.addFilterAfter(new RealmValidationFilter(accounts, properties, writer), SecurityContextHolderFilter.class);
        return http.build();
    }
}
