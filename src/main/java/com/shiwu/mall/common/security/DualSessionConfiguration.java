package com.shiwu.mall.common.security;

import java.io.IOException;
import java.util.List;
import com.shiwu.mall.common.exception.CommonErrorCode;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;

/**
 * 显式维护两个会话仓库及其过滤器和事件生命周期
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
public class DualSessionConfiguration {

    /**
     * 开启索引过期清理依赖的 Redis 键事件
     */
    @Bean
    public InitializingBean sessionRedisNotifications(RedisConnectionFactory factory) {
        return () -> {
            try (var connection = factory.getConnection()) {
                new org.springframework.session.data.redis.config.ConfigureNotifyKeyspaceEventsAction().configure(connection);
            }
        };
    }

    /**
     * 提供会话专用序列化模板
     */
    @Bean
    public RedisTemplate<String, Object> sessionRedisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }

    /**
     * 建立管理端索引会话仓库
     */
    @Bean
    public RedisIndexedSessionRepository adminSessionRepository(
            @Qualifier("sessionRedisTemplate") RedisTemplate<String, Object> template,
            AuthProperties properties, ApplicationEventPublisher publisher,
            @Value("${spring.data.redis.database:0}") int database) {
        RedisIndexedSessionRepository repository = repository(template, "ADMIN", properties, publisher);
        repository.setDatabase(database);
        return repository;
    }

    /**
     * 建立会员端索引会话仓库
     */
    @Bean
    public RedisIndexedSessionRepository h5SessionRepository(
            @Qualifier("sessionRedisTemplate") RedisTemplate<String, Object> template,
            AuthProperties properties, ApplicationEventPublisher publisher,
            @Value("${spring.data.redis.database:0}") int database) {
        RedisIndexedSessionRepository repository = repository(template, "H5", properties, publisher);
        repository.setDatabase(database);
        return repository;
    }

    /**
     * 订阅两套仓库的创建与过期事件
     */
    @Bean
    public RedisMessageListenerContainer sessionEventContainer(RedisConnectionFactory factory,
            @Qualifier("adminSessionRepository") RedisIndexedSessionRepository admin,
            @Qualifier("h5SessionRepository") RedisIndexedSessionRepository h5) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        for (RedisIndexedSessionRepository repository : List.of(admin, h5)) {
            container.addMessageListener(repository, new PatternTopic(repository.getSessionCreatedChannelPrefix() + "*"));
            container.addMessageListener(repository, new PatternTopic(repository.getSessionDeletedChannel()));
            container.addMessageListener(repository, new PatternTopic(repository.getSessionExpiredChannel()));
        }
        return container;
    }

    /**
     * 仅为管理端 URL 包装会话
     */
    @Bean
    public FilterRegistrationBean<Filter> adminSessionFilter(
            @Qualifier("adminSessionRepository") RedisIndexedSessionRepository repository,
            AuthProperties properties, SecurityResponseWriter writer) {
        return registration(repository, "ADMIN", properties, writer);
    }

    /**
     * 仅为会员端 URL 包装会话
     */
    @Bean
    public FilterRegistrationBean<Filter> h5SessionFilter(
            @Qualifier("h5SessionRepository") RedisIndexedSessionRepository repository,
            AuthProperties properties, SecurityResponseWriter writer) {
        return registration(repository, "H5", properties, writer);
    }

    /**
     * 为仓库配置独立命名空间和过期清理任务
     */
    private RedisIndexedSessionRepository repository(RedisTemplate<String, Object> template, String realm,
            AuthProperties properties, ApplicationEventPublisher publisher) {
        RedisIndexedSessionRepository repository = new RedisIndexedSessionRepository(template);
        repository.setRedisKeyNamespace(properties.getSessionPrefix() + ":" + realm.toLowerCase(java.util.Locale.ROOT));
        repository.setDefaultMaxInactiveInterval(properties.idle(realm));
        repository.setApplicationEventPublisher(publisher);
        repository.setCleanupCron("0 * * * * *");
        return repository;
    }

    /**
     * 注册在安全链之前运行的域限定会话及故障边界
     */
    private FilterRegistrationBean<Filter> registration(RedisIndexedSessionRepository repository, String realm,
            AuthProperties properties, SecurityResponseWriter writer) {
        String path = "ADMIN".equals(realm) ? "/api/admin" : "/api/h5";
        DefaultCookieSerializer serializer = new DefaultCookieSerializer();
        serializer.setCookieName("SHIWU_" + realm + "_SESSION");
        serializer.setCookiePath(path);
        serializer.setUseHttpOnlyCookie(true);
        serializer.setUseSecureCookie(properties.isSecureCookie());
        serializer.setSameSite("Lax");
        CookieHttpSessionIdResolver resolver = new CookieHttpSessionIdResolver();
        resolver.setCookieSerializer(serializer);
        SessionRepositoryFilter<?> sessionFilter = new SessionRepositoryFilter<>(repository);
        sessionFilter.setHttpSessionIdResolver(resolver);
        Filter guardedFilter = (request, response, chain) -> {
            try {
                sessionFilter.doFilter(request, response, chain);
            } catch (Exception exception) {
                Throwable cause = exception;
                while (cause != null && !(cause instanceof DataAccessException)) {
                    cause = cause.getCause();
                }
                if (cause != null && !response.isCommitted()) {
                    response.resetBuffer();
                    writer.write((jakarta.servlet.http.HttpServletRequest) request,
                            (jakarta.servlet.http.HttpServletResponse) response, 503, CommonErrorCode.INTERNAL_ERROR);
                } else if (exception instanceof IOException io) {
                    throw io;
                } else if (exception instanceof ServletException servlet) {
                    throw servlet;
                } else {
                    throw new ServletException(exception);
                }
            }
        };
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(guardedFilter);
        registration.setName(realm.toLowerCase(java.util.Locale.ROOT) + "SessionFilter");
        registration.addUrlPatterns(path + "/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        return registration;
    }
}
