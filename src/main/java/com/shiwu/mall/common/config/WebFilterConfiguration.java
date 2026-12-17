package com.shiwu.mall.common.config;

import com.shiwu.mall.common.web.HttpAccessLogFilter;
import com.shiwu.mall.common.web.HttpLogSanitizer;
import com.shiwu.mall.common.web.RequestIdFilter;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * 统一注册请求编号与接口日志过滤器，覆盖请求及错误转发
 */
@Configuration(proxyBeanMethods = false)
public class WebFilterConfiguration {

    /**
     * 优先建立请求编号，使后续日志都能关联请求
     */
    @Bean
    public FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
        FilterRegistrationBean<RequestIdFilter> registration = new FilterRegistrationBean<>(new RequestIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        registration.setAsyncSupported(true);
        return registration;
    }

    /**
     * 在请求编号上下文内统一记录接口信息
     */
    @Bean
    public FilterRegistrationBean<HttpAccessLogFilter> httpAccessLogFilter(HttpLogSanitizer httpLogSanitizer,
            @Value("${app.http-log.max-body-bytes:4096}") int maxBodyBytes) {
        FilterRegistrationBean<HttpAccessLogFilter> registration =
                new FilterRegistrationBean<>(new HttpAccessLogFilter(httpLogSanitizer, maxBodyBytes));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        registration.setAsyncSupported(true);
        return registration;
    }
}
