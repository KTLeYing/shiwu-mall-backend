package com.shiwu.mall;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 启动拾物商城后端应用
 */
@SpringBootApplication(excludeName = "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration")
public class ShiwuMallBackendApplication {

    /**
     * 初始化 Spring Boot 应用及内嵌服务
     */
    public static void main(String[] args) {
        SpringApplication.run(ShiwuMallBackendApplication.class, args);
    }
}
