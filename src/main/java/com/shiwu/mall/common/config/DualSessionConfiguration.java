package com.shiwu.mall.common.config;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import com.shiwu.mall.common.exception.CommonErrorCode;
import com.shiwu.mall.common.security.SecurityResponseWriter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.session.data.redis.config.ConfigureNotifyKeyspaceEventsAction;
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
    public InitializingBean sessionRedisNotifications(RedisConnectionFactory redisConnectionFactory) {
        return () -> {
            try (var connection = redisConnectionFactory.getConnection()) {
                new ConfigureNotifyKeyspaceEventsAction().configure(connection);
            }
        };
    }

    /**
     * 提供会话专用序列化模板
     */
    @Bean
    public RedisTemplate<String, Object> sessionRedisTemplate(RedisConnectionFactory redisConnectionFactory) {
        RedisTemplate<String, Object> sessionRedisTemplate = new RedisTemplate<>();
        sessionRedisTemplate.setConnectionFactory(redisConnectionFactory);
        sessionRedisTemplate.setKeySerializer(new StringRedisSerializer());
        sessionRedisTemplate.setHashKeySerializer(new StringRedisSerializer());
        sessionRedisTemplate.afterPropertiesSet();
        return sessionRedisTemplate;
    }

    /**
     * 建立管理端索引会话仓库
     */
    @Bean
    public RedisIndexedSessionRepository adminSessionRepository(
            @Qualifier("sessionRedisTemplate") RedisTemplate<String, Object> sessionRedisTemplate,
            AuthProperties authProperties, ApplicationEventPublisher applicationEventPublisher,
            @Value("${spring.data.redis.database:0}") int database) {
        RedisIndexedSessionRepository sessionRepository = repository(sessionRedisTemplate, "ADMIN", authProperties, applicationEventPublisher);
        sessionRepository.setDatabase(database);
        return sessionRepository;
    }

    /**
     * 建立会员端索引会话仓库
     */
    @Bean
    public RedisIndexedSessionRepository h5SessionRepository(
            @Qualifier("sessionRedisTemplate") RedisTemplate<String, Object> sessionRedisTemplate,
            AuthProperties authProperties, ApplicationEventPublisher applicationEventPublisher,
            @Value("${spring.data.redis.database:0}") int database) {
        RedisIndexedSessionRepository sessionRepository = repository(sessionRedisTemplate, "H5", authProperties, applicationEventPublisher);
        sessionRepository.setDatabase(database);
        return sessionRepository;
    }

    /**
     * 订阅两套仓库的创建与过期事件
     */
    @Bean
    public RedisMessageListenerContainer sessionEventContainer(RedisConnectionFactory redisConnectionFactory,
            @Qualifier("adminSessionRepository") RedisIndexedSessionRepository adminSessionRepository,
            @Qualifier("h5SessionRepository") RedisIndexedSessionRepository h5SessionRepository) {
        RedisMessageListenerContainer redisMessageListenerContainer = new RedisMessageListenerContainer();
        redisMessageListenerContainer.setConnectionFactory(redisConnectionFactory);
        for (RedisIndexedSessionRepository sessionRepository : List.of(adminSessionRepository, h5SessionRepository)) {
            redisMessageListenerContainer.addMessageListener(sessionRepository, new PatternTopic(sessionRepository.getSessionCreatedChannelPrefix() + "*"));
            redisMessageListenerContainer.addMessageListener(sessionRepository, new PatternTopic(sessionRepository.getSessionDeletedChannel()));
            redisMessageListenerContainer.addMessageListener(sessionRepository, new PatternTopic(sessionRepository.getSessionExpiredChannel()));
        }
        return redisMessageListenerContainer;
    }

    /**
     * 仅为管理端 URL 包装会话
     */
    @Bean
    public FilterRegistrationBean<Filter> adminSessionFilter(
            @Qualifier("adminSessionRepository") RedisIndexedSessionRepository sessionRepository,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter) {
        return registration(sessionRepository, "ADMIN", authProperties, securityResponseWriter);
    }

    /**
     * 仅为会员端 URL 包装会话
     */
    @Bean
    public FilterRegistrationBean<Filter> h5SessionFilter(
            @Qualifier("h5SessionRepository") RedisIndexedSessionRepository sessionRepository,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter) {
        return registration(sessionRepository, "H5", authProperties, securityResponseWriter);
    }

    /**
     * 为仓库配置独立命名空间和过期清理任务
     */
    private RedisIndexedSessionRepository repository(RedisTemplate<String, Object> sessionRedisTemplate, String realm,
            AuthProperties authProperties, ApplicationEventPublisher applicationEventPublisher) {
        RedisIndexedSessionRepository sessionRepository = new RedisIndexedSessionRepository(sessionRedisTemplate);
        sessionRepository.setRedisKeyNamespace(authProperties.getSessionPrefix() + ":" + realm.toLowerCase(Locale.ROOT));
        sessionRepository.setDefaultMaxInactiveInterval(authProperties.idle(realm));
        sessionRepository.setApplicationEventPublisher(applicationEventPublisher);
        sessionRepository.setCleanupCron("0 * * * * *");
        return sessionRepository;
    }

    /**
     * 注册在安全链之前运行的域限定会话及故障边界
     */
    private FilterRegistrationBean<Filter> registration(RedisIndexedSessionRepository sessionRepository, String realm,
            AuthProperties authProperties, SecurityResponseWriter securityResponseWriter) {
        String path = "ADMIN".equals(realm) ? "/api/admin" : "/api/h5";
        DefaultCookieSerializer cookieSerializer = new DefaultCookieSerializer();
        cookieSerializer.setCookieName("SHIWU_" + realm + "_SESSION");
        cookieSerializer.setCookiePath(path);
        cookieSerializer.setUseHttpOnlyCookie(true);
        cookieSerializer.setUseSecureCookie(authProperties.isSecureCookie());
        cookieSerializer.setSameSite("Lax");
        CookieHttpSessionIdResolver cookieHttpSessionIdResolver = new CookieHttpSessionIdResolver();
        cookieHttpSessionIdResolver.setCookieSerializer(cookieSerializer);
        SessionRepositoryFilter<?> sessionFilter = new SessionRepositoryFilter<>(sessionRepository);
        sessionFilter.setHttpSessionIdResolver(cookieHttpSessionIdResolver);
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
                    securityResponseWriter.write((HttpServletRequest) request,
                            (HttpServletResponse) response, 200, CommonErrorCode.INTERNAL_ERROR);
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
        registration.setName(realm.toLowerCase(Locale.ROOT) + "SessionFilter");
        registration.addUrlPatterns(path + "/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        return registration;
    }
}
