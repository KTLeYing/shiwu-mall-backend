package com.shiwu.mall.common.config;

import java.util.List;
import java.util.Map;

import com.shiwu.mall.common.exception.CommonErrorCode;
import com.shiwu.mall.common.security.RealmAccountService;
import com.shiwu.mall.common.security.RealmAuthenticationProvider;
import com.shiwu.mall.common.security.RealmValidationFilter;
import com.shiwu.mall.common.security.SecurityAuditLogger;
import com.shiwu.mall.common.security.SecurityResponseWriter;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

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
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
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
    public SecurityFilterChain adminSecurity(HttpSecurity httpSecurity, List<RealmAccountService> realmAccountServices,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter,
            HttpSessionCsrfTokenRepository csrfTokenRepository, HttpSessionSecurityContextRepository securityContextRepository) throws Exception {
        return chain(httpSecurity, "ADMIN", realmAccountServices, authProperties, securityResponseWriter, csrfTokenRepository, securityContextRepository);
    }

    /**
     * 构建会员端认证授权边界
     */
    @Bean
    @Order(2)
    public SecurityFilterChain h5Security(HttpSecurity httpSecurity, List<RealmAccountService> realmAccountServices,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter,
            HttpSessionCsrfTokenRepository csrfTokenRepository, HttpSessionSecurityContextRepository securityContextRepository) throws Exception {
        return chain(httpSecurity, "H5", realmAccountServices, authProperties, securityResponseWriter, csrfTokenRepository, securityContextRepository);
    }

    /**
     * 未登记请求默认拒绝且允许真实错误分派
     */
    @Bean
    @Order(3)
    public SecurityFilterChain fallbackSecurity(HttpSecurity httpSecurity, SecurityResponseWriter securityResponseWriter) throws Exception {
        httpSecurity.requestCache(cache -> cache.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS));
        httpSecurity.formLogin(form -> form.disable()).httpBasic(basic -> basic.disable()).logout(logout -> logout.disable());
        httpSecurity.csrf(csrfTokenRepository -> csrfTokenRepository.disable()).authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll().anyRequest().denyAll());
        httpSecurity.exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> securityResponseWriter.write(request, response, 401,
                        CommonErrorCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, exception) -> {
                    SecurityAuditLogger.denied(request);
                    securityResponseWriter.write(request, response, 403, CommonErrorCode.FORBIDDEN);
                }));
        return httpSecurity.build();
    }

    /**
     * 显式登记允许访问的入口及每个业务接口权限
     */
    private SecurityFilterChain chain(HttpSecurity httpSecurity, String realm, List<RealmAccountService> realmAccountServices,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter, HttpSessionCsrfTokenRepository csrfTokenRepository,
            HttpSessionSecurityContextRepository securityContextRepository) throws Exception {
        String prefix = "ADMIN".equals(realm) ? "/api/admin" : "/api/h5";
        RealmAccountService realmAccountService = realmAccountServices.stream().filter(service -> realm.equals(service.realm())).findFirst().orElseThrow();
        httpSecurity.securityMatcher(prefix + "/**");
        httpSecurity.authenticationProvider(new RealmAuthenticationProvider(realmAccountService));
        httpSecurity.securityContext(context -> context.securityContextRepository(securityContextRepository).requireExplicitSave(true));
        httpSecurity.csrf(config -> config.csrfTokenRepository(csrfTokenRepository).csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler()));
        httpSecurity.requestCache(cache -> cache.disable()).formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable()).logout(logout -> logout.disable());
        httpSecurity.authorizeHttpRequests(auth -> {
            auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
            auth.requestMatchers(HttpMethod.GET, prefix + "/auth/csrf").permitAll();
            auth.requestMatchers(HttpMethod.POST, prefix + "/auth/login", prefix + "/auth/logout").permitAll();
            if ("H5".equals(realm)) {
                auth.requestMatchers(HttpMethod.POST, prefix + "/auth/register").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/operations/topic/list", prefix + "/operations/topic/detail/*",
                        prefix + "/operations/topic/image/*").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/search/suggest", prefix + "/search/hot").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/search/history").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/search/history/save", prefix + "/search/history/remove",
                        prefix + "/search/history/clear").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/security/password/reset/send",
                        prefix + "/member/security/password/reset").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/security/summary").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/security/email/send",
                        prefix + "/member/security/email/verify", prefix + "/member/security/password/change").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/contact/options").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/contact", prefix + "/notification/page", prefix + "/notification/unread-count").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/contact/save", prefix + "/notification/read", prefix + "/notification/read-all").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/category/list", prefix + "/product/page",
                        prefix + "/product/detail/*", prefix + "/product/banner/list", prefix + "/product/image/*").permitAll();
                auth.requestMatchers(prefix + "/test/hello").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/auth/me").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/cart/list", prefix + "/member/address/list").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/profile", prefix + "/member/profile/avatar").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/profile/save").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/product/state/*",
                        prefix + "/member/product/favorites", prefix + "/member/product/history").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/product/favorite", prefix + "/member/product/visit",
                        prefix + "/member/product/history/remove", prefix + "/member/product/history/clear").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/order/page", prefix + "/order/options", prefix + "/order/detail/*",
                        prefix + "/order/image/*").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/order/preview", prefix + "/order/create", prefix + "/order/cancel",
                        prefix + "/order/rebuy").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/payment/config", prefix + "/payment/result/*").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/payment/mock", prefix + "/order/receive").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/coupon/center", prefix + "/coupon/mine").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/coupon/claim").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/refund/order/*").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/review/product/*").permitAll();
                auth.requestMatchers(HttpMethod.GET, prefix + "/review/eligible/*", prefix + "/review/mine").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/review/submit").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/refund/apply").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/cart/add", prefix + "/cart/update", prefix + "/cart/select",
                        prefix + "/cart/remove", prefix + "/member/address/save", prefix + "/member/address/default",
                        prefix + "/member/address/delete").authenticated();
            } else {
                auth.requestMatchers(HttpMethod.GET, prefix + "/auth/me", prefix + "/auth/menus").authenticated();
                auth.requestMatchers(HttpMethod.GET, prefix + "/operations/topic/options", prefix + "/operations/topic/product-options",
                        prefix + "/operations/topic/image/*").hasAnyAuthority("operations:topic:read", "operations:topic:write");
                auth.requestMatchers(HttpMethod.GET, prefix + "/operations/topic/list", prefix + "/operations/topic/detail/*")
                        .hasAuthority("operations:topic:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/operations/topic/save", prefix + "/operations/topic/delete",
                        prefix + "/operations/topic/image/upload").hasAuthority("operations:topic:write");
                auth.requestMatchers(HttpMethod.GET, prefix + "/search/options", prefix + "/search/hot/list").hasAuthority("search:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/search/hot/save", prefix + "/search/hot/delete").hasAuthority("search:write");
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/category/list")
                        .hasAnyAuthority("product:read", "product:write", "product:category", "product:home");
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/page").hasAnyAuthority("product:read", "product:home");
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/detail/*").hasAnyAuthority("product:read", "product:write");
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/options", prefix + "/product/image/*")
                        .hasAnyAuthority("product:read", "product:write", "product:home");
                auth.requestMatchers(HttpMethod.GET, prefix + "/product/banner/list").hasAuthority("product:home");
                auth.requestMatchers(HttpMethod.POST, prefix + "/product/category/save", prefix + "/product/category/delete")
                        .hasAuthority("product:category");
                auth.requestMatchers(HttpMethod.POST, prefix + "/product/save", prefix + "/product/change-status", prefix + "/product/delete",
                        prefix + "/product/batch-status")
                        .hasAuthority("product:write");
                auth.requestMatchers(HttpMethod.POST, prefix + "/product/image/upload").hasAnyAuthority("product:write", "product:home");
                auth.requestMatchers(HttpMethod.POST, prefix + "/product/banner/save", prefix + "/product/banner/delete")
                        .hasAuthority("product:home");
                auth.requestMatchers(HttpMethod.GET, prefix + "/workbench/summary").hasAuthority("workbench:read");
                auth.requestMatchers(HttpMethod.GET, prefix + "/report/dashboard").hasAuthority("workbench:read");
                auth.requestMatchers(HttpMethod.GET, prefix + "/member/page", prefix + "/member/detail/*",
                        prefix + "/member/orders/*").hasAuthority("member:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/member/change-status").hasAuthority("member:status");
                auth.requestMatchers(HttpMethod.GET, prefix + "/order/page", prefix + "/order/detail/*", prefix + "/order/options",
                        prefix + "/order/image/*").hasAuthority("order:read");
                auth.requestMatchers(HttpMethod.GET, prefix + "/order/export").access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasAuthority("order:read"),
                        AuthorityAuthorizationManager.hasAuthority("order:export")));
                auth.requestMatchers(HttpMethod.GET, prefix + "/inventory/page", prefix + "/inventory/log").hasAuthority("inventory:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/inventory/adjust").hasAuthority("inventory:write");
                auth.requestMatchers(HttpMethod.POST, prefix + "/inventory/warning/save").hasAuthority("inventory:warning");
                auth.requestMatchers(HttpMethod.POST, prefix + "/order/ship").hasAuthority("order:ship");
                auth.requestMatchers(HttpMethod.GET, prefix + "/coupon/page").hasAuthority("coupon:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/coupon/save", prefix + "/coupon/change-status").hasAuthority("coupon:write");
                auth.requestMatchers(HttpMethod.POST, prefix + "/coupon/grant").hasAuthority("coupon:grant");
                auth.requestMatchers(HttpMethod.GET, prefix + "/notification/options", prefix + "/notification/page").hasAuthority("notification:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/notification/retry").access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasAuthority("notification:read"),
                        AuthorityAuthorizationManager.hasAuthority("notification:retry")));
                auth.requestMatchers(HttpMethod.GET, prefix + "/refund/page", prefix + "/refund/options").hasAuthority("refund:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/refund/review").hasAuthority("refund:review");
                auth.requestMatchers(HttpMethod.GET, prefix + "/review/page", prefix + "/review/options").hasAuthority("review:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/review/moderate").hasAuthority("review:moderate");
                auth.requestMatchers(HttpMethod.POST, prefix + "/review/reply").hasAuthority("review:reply");
                auth.requestMatchers(HttpMethod.GET, prefix + "/account/page").hasAuthority("admin:user:read");
                auth.requestMatchers(HttpMethod.POST, prefix + "/account/change-status").hasAuthority("admin:user:status");
                auth.requestMatchers(HttpMethod.GET, prefix + "/audit/page", prefix + "/role/list", prefix + "/permission/list",
                        prefix + "/menu/list").authenticated();
                auth.requestMatchers(HttpMethod.POST, prefix + "/account/create", prefix + "/account/roles",
                        prefix + "/role/save", prefix + "/role/change-status",
                        prefix + "/role/permissions", prefix + "/permission/save", prefix + "/menu/save",
                        prefix + "/menu/change-status").authenticated();
            }
            auth.anyRequest().denyAll();
        });
        httpSecurity.exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                securityResponseWriter.write(request, response, 401, CommonErrorCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, exception) -> {
                    if (!(exception instanceof CsrfException)) {
                        SecurityAuditLogger.denied(request);
                    }
                    securityResponseWriter.write(request, response, 403,
                            exception instanceof CsrfException ? CommonErrorCode.CSRF_INVALID : CommonErrorCode.FORBIDDEN);
                }));
        httpSecurity.addFilterAfter(new RealmValidationFilter(realmAccountService, authProperties, securityResponseWriter), SecurityContextHolderFilter.class);
        return httpSecurity.build();
    }
}
