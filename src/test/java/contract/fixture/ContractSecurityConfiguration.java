package contract.fixture;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 仅为既有框架协议测试开放测试控制器和 Hello 路径
 */
@TestConfiguration(proxyBeanMethods = false)
public class ContractSecurityConfiguration {

    /**
     * 允许框架协议测试独立覆盖其原有异常契约
     */
    @Bean
    @Order(0)
    public SecurityFilterChain contractSecurity(HttpSecurity http) throws Exception {
        return http.securityMatcher("/__contract/**", "/api/h5/test/**").csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }
}
