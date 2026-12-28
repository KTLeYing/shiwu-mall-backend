package com.shiwu.mall.common.util;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 提供多实例共享的 Redis 字符串、JSON 缓存及原子操作
 */
@Component
@RequiredArgsConstructor
public class RedisUtil {

    private static final DefaultRedisScript<Long> SINGLE_USE = new DefaultRedisScript<>(
            "local value=redis.call('GET',KEYS[1]); if not value then return 0 end; "
                    + "if value==ARGV[1] then redis.call('DEL',KEYS[1],KEYS[2]); return 1 end; "
                    + "local attempts=redis.call('INCR',KEYS[2]); "
                    + "redis.call('PEXPIRE',KEYS[2],math.max(1,redis.call('PTTL',KEYS[1]))); "
                    + "if attempts>=tonumber(ARGV[2]) then redis.call('DEL',KEYS[1],KEYS[2]) end; return 0",
            Long.class);

    private static final DefaultRedisScript<Long> COMPARE_DELETE = new DefaultRedisScript<>(
            "if redis.call('GET',KEYS[1])==ARGV[1] then return redis.call('DEL',KEYS[1]) end; return 0", Long.class);

    private static final DefaultRedisScript<Long> SET_SINGLE_USE = new DefaultRedisScript<>(
            "redis.call('SET',KEYS[1],ARGV[1],'PX',ARGV[2]); redis.call('DEL',KEYS[2]); return 1", Long.class);

    private static final DefaultRedisScript<Long> INCREMENT_WITH_EXPIRATION = new DefaultRedisScript<>(
            "local value=redis.call('INCRBY',KEYS[1],ARGV[1]); "
                    + "if redis.call('PTTL',KEYS[1])<0 then redis.call('PEXPIRE',KEYS[1],ARGV[2]) end; return value",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    private final ObjectMapper objectMapper;

    /**
     * 写入字符串并在同一条命令中设置过期时间
     */
    public void set(String key, String value, Duration timeToLive) {
        validateKey(key);
        Assert.notNull(value, "Redis 值不能为空");
        validateExpiration(timeToLive);
        stringRedisTemplate.opsForValue().set(key, value, timeToLive);
    }

    /**
     * 读取字符串，键不存在时返回 null
     */
    public String get(String key) {
        validateKey(key);
        return stringRedisTemplate.opsForValue().get(key);
    }

    /**
     * 使用应用统一的 JSON 编码器写入对象并设置过期时间
     */
    public void setJson(String key, Object value, Duration timeToLive) {
        validateKey(key);
        Assert.notNull(value, "Redis 对象不能为空");
        validateExpiration(timeToLive);
        set(key, objectMapper.writeValueAsString(value), timeToLive);
    }

    /**
     * 按明确类型读取 JSON 对象，缓存未命中时返回 null
     */
    public <T> T getJson(String key, Class<T> valueType) {
        Assert.notNull(valueType, "缓存对象类型不能为空");
        String json = get(key);
        return json == null ? null : objectMapper.readValue(json, valueType);
    }

    /**
     * 按泛型类型读取 JSON，适用于列表和嵌套对象
     */
    public <T> T getJson(String key, TypeReference<T> valueType) {
        Assert.notNull(valueType, "缓存对象类型不能为空");
        String json = get(key);
        return json == null ? null : objectMapper.readValue(json, valueType);
    }

    /**
     * 删除指定键并返回是否实际删除
     */
    public boolean delete(String key) {
        validateKey(key);
        return requireResult(stringRedisTemplate.delete(key));
    }

    /**
     * 删除明确列出的键并返回删除数量，空集合返回 0
     */
    public long delete(Collection<String> keys) {
        Assert.notNull(keys, "Redis 键集合不能为空");
        keys.forEach(RedisUtil::validateKey);
        return keys.isEmpty() ? 0 : requireResult(stringRedisTemplate.delete(keys));
    }

    /**
     * 判断指定键是否存在
     */
    public boolean exists(String key) {
        validateKey(key);
        return requireResult(stringRedisTemplate.hasKey(key));
    }

    /**
     * 更新指定键的过期时间，键不存在时返回 false
     */
    public boolean expire(String key, Duration timeToLive) {
        validateKey(key);
        validateExpiration(timeToLive);
        return requireResult(stringRedisTemplate.expire(key, timeToLive));
    }

    /**
     * 查询剩余有效秒数，-1 表示永久有效，-2 表示键不存在
     */
    public long getExpire(String key) {
        validateKey(key);
        return requireResult(stringRedisTemplate.getExpire(key, TimeUnit.SECONDS));
    }

    /**
     * 原子地在键不存在时写入并设置过期时间，不覆盖已有值
     */
    public boolean setIfAbsent(String key, String value, Duration timeToLive) {
        validateKey(key);
        Assert.notNull(value, "Redis 值不能为空");
        validateExpiration(timeToLive);
        return requireResult(stringRedisTemplate.opsForValue().setIfAbsent(key, value, timeToLive));
    }

    /**
     * 原子递增并为无有效期的计数键设置过期窗口，已有窗口不续期
     */
    public long increment(String key, long delta, Duration timeToLive) {
        validateKey(key);
        validateExpiration(timeToLive);
        return requireResult(stringRedisTemplate.execute(INCREMENT_WITH_EXPIRATION, List.of(key),
                Long.toString(delta), Long.toString(timeToLive.toMillis())));
    }

    /**
     * 原子比较并消费一次性值，失败达到上限时销毁，计数不超过原有效期
     */
    public boolean consumeSingleUse(String key, String expected, int maxAttempts) {
        validateKey(key);
        Assert.notNull(expected, "比较值不能为空");
        Assert.isTrue(maxAttempts > 0, "尝试次数必须为正数");
        return requireResult(stringRedisTemplate.execute(SINGLE_USE, List.of(key, key + ":attempts"),
                expected, Integer.toString(maxAttempts))) == 1;
    }

    /**
     * 写入全新一次性值并原子重置原尝试计数
     */
    public void setSingleUse(String key, String value, Duration timeToLive) {
        validateKey(key);
        Assert.notNull(value, "一次性值不能为空");
        validateExpiration(timeToLive);
        requireResult(stringRedisTemplate.execute(SET_SINGLE_USE, List.of(key, key + ":attempts"),
                value, Long.toString(timeToLive.toMillis())));
    }

    /**
     * 仅删除仍与预期相同的值，避免清理操作覆盖新请求
     */
    public boolean deleteIfEqual(String key, String expected) {
        validateKey(key);
        Assert.notNull(expected, "比较值不能为空");
        return requireResult(stringRedisTemplate.execute(COMPARE_DELETE, List.of(key), expected)) == 1;
    }

    /**
     * 校验键名，具体环境和业务前缀由调用方统一规划
     */
    private static void validateKey(String key) {
        Assert.hasText(key, "Redis 键不能为空");
    }

    /**
     * 要求缓存显式提供至少一毫秒的有效期
     */
    private static void validateExpiration(Duration timeToLive) {
        Assert.notNull(timeToLive, "Redis 过期时间不能为空");
        Assert.isTrue(timeToLive.toMillis() > 0, "Redis 过期时间必须至少为一毫秒");
    }

    /**
     * 拒绝事务排队或管道模式中的空结果，防止把异常状态当作正常结果
     */
    private static <T> T requireResult(T result) {
        Assert.state(result != null, "Redis 同步操作未返回结果，不支持在事务排队或管道回调中调用");
        return result;
    }
}
