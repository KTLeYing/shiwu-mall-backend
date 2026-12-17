package com.shiwu.mall.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 使用 Redis 原子脚本维护各端独立登录频率
 */
@Component
public class LoginRateLimiter {

    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; return n", Long.class);

    private static final DefaultRedisScript<Long> FAILURE = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],900) end; "
                    + "if n>=5 then redis.call('SET',KEYS[2],'1','EX',900) end; return n", Long.class);

    private final StringRedisTemplate redis;

    private final AuthProperties properties;

    /**
     * 注入字符串 Redis 操作入口
     */
    public LoginRateLimiter(StringRedisTemplate redis, AuthProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    /**
     * 限制来源每分钟请求次数及账号失败次数
     */
    public boolean allow(String realm, String username, String ip) {
        Long count = redis.execute(INCREMENT, List.of(properties.getLoginPrefix() + ":" + realm + ":ip:" + digest(ip)), "60");
        Boolean blocked = redis.hasKey(key(realm, username, ip) + ":blocked");
        return count != null && count <= 30 && !Boolean.TRUE.equals(blocked);
    }

    /**
     * 原子记录账号与来源组合的失败窗口
     */
    public void failed(String realm, String username, String ip) {
        String key = key(realm, username, ip);
        redis.execute(FAILURE, List.of(key, key + ":blocked"));
    }

    /**
     * 认证成功后清理组合失败计数
     */
    public void succeeded(String realm, String username, String ip) {
        String key = key(realm, username, ip);
        redis.delete(List.of(key, key + ":blocked"));
    }

    /**
     * 避免在限流键中暴露登录名
     */
    private String key(String realm, String username, String ip) {
        return properties.getLoginPrefix() + ":" + realm + ":account:" + digest(CredentialRules.normalize(username) + "|" + ip);
    }

    /**
     * 将规范化标识摘要化为稳定键
     */
    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("缺少摘要算法", exception);
        }
    }
}
