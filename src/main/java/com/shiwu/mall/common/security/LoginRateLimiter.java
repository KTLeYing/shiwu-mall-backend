package com.shiwu.mall.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import com.shiwu.mall.common.config.AuthProperties;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 使用 Redis 原子脚本维护各端独立登录频率
 */
@Component
@RequiredArgsConstructor
public class LoginRateLimiter {

    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; return n", Long.class);

    private static final DefaultRedisScript<Long> FAILURE = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],900) end; "
                    + "if n>=5 then redis.call('SET',KEYS[2],'1','EX',900) end; return n", Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    private final AuthProperties authProperties;

    /**
     * 限制来源每分钟请求次数及账号失败次数
     */
    public boolean allow(String realm, String username, String clientIp) {
        Long count = stringRedisTemplate.execute(INCREMENT, List.of(authProperties.getLoginPrefix() + ":" + realm + ":ip:" + digest(clientIp)), "60");
        Boolean blocked = stringRedisTemplate.hasKey(key(realm, username, clientIp) + ":blocked");
        return count != null && count <= 30 && !Boolean.TRUE.equals(blocked);
    }

    /**
     * 原子记录账号与来源组合的失败窗口
     */
    public void failed(String realm, String username, String clientIp) {
        String key = key(realm, username, clientIp);
        stringRedisTemplate.execute(FAILURE, List.of(key, key + ":blocked"));
    }

    /**
     * 认证成功后清理组合失败计数
     */
    public void succeeded(String realm, String username, String clientIp) {
        String key = key(realm, username, clientIp);
        stringRedisTemplate.delete(List.of(key, key + ":blocked"));
    }

    /**
     * 避免在限流键中暴露登录名
     */
    private String key(String realm, String username, String clientIp) {
        return authProperties.getLoginPrefix() + ":" + realm + ":account:" + digest(CredentialRules.normalize(username) + "|" + clientIp);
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
