package com.shiwu.mall.common;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.shiwu.mall.common.util.RedisUtil;

import lombok.Data;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用真实 Redis 隔离键验证通用缓存与跨调用原子操作
 */
class RedisUtilTests {

    private LettuceConnectionFactory connectionFactory;

    private RedisUtil redisUtil;

    private RedisUtil secondRedisUtil;

    private final Set<String> ownedKeys = ConcurrentHashMap.newKeySet();

    /**
     * 连接测试 Redis 并使用两个工具实例模拟独立调用方
     */
    @BeforeEach
    void initializeRedis() {
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration("127.0.0.1", 6379);
        configuration.setDatabase(15);
        connectionFactory = new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();
        connectionFactory.start();
        redisUtil = new RedisUtil(new StringRedisTemplate(connectionFactory), JsonMapper.builder().build());
        secondRedisUtil = new RedisUtil(new StringRedisTemplate(connectionFactory), JsonMapper.builder().build());
    }

    /**
     * 仅清理本项测试拥有的键并释放连接
     */
    @AfterEach
    void cleanOwnedKeys() {
        try {
            if (redisUtil != null && !ownedKeys.isEmpty()) {
                redisUtil.delete(ownedKeys);
            }
        } finally {
            if (connectionFactory != null) {
                connectionFactory.destroy();
            }
        }
    }

    /**
     * 字符串缓存支持跨实例读取、过期时间与删除
     */
    @Test
    void stringsExposeExplicitExpirationAndMissingValues() {
        String key = ownedKey();
        assertThat(redisUtil.get(key)).isNull();
        assertThat(redisUtil.getExpire(key)).isEqualTo(-2);
        redisUtil.set(key, "拾物商城", Duration.ofMinutes(1));
        assertThat(secondRedisUtil.get(key)).isEqualTo("拾物商城");
        assertThat(redisUtil.exists(key)).isTrue();
        assertThat(redisUtil.getExpire(key)).isBetween(1L, 60L);
        assertThat(redisUtil.expire(key, Duration.ofMinutes(2))).isTrue();
        assertThat(redisUtil.getExpire(key)).isBetween(61L, 120L);
        assertThat(redisUtil.delete(key)).isTrue();
        assertThat(redisUtil.exists(key)).isFalse();
    }

    /**
     * JSON 对象及泛型列表通过明确类型还原
     */
    @Test
    void jsonSupportsObjectsAndGenericCollections() {
        String objectKey = ownedKey();
        String listKey = ownedKey();
        CacheEntry entry = new CacheEntry();
        entry.setName("陶瓷杯");
        entry.setQuantity(2);
        redisUtil.setJson(objectKey, entry, Duration.ofMinutes(1));
        assertThat(secondRedisUtil.getJson(objectKey, CacheEntry.class)).isEqualTo(entry);
        redisUtil.setJson(listKey, List.of(entry), Duration.ofMinutes(1));
        List<CacheEntry> entries = secondRedisUtil.getJson(listKey, new TypeReference<List<CacheEntry>>() { });
        assertThat(entries).containsExactly(entry);
    }

    /**
     * 多调用方竞争同一个键时只有一个写入成功且保留过期时间
     */
    @Test
    void setIfAbsentHasOneWinnerAcrossConcurrentCallers() throws Exception {
        String key = ownedKey();
        var executor = Executors.newFixedThreadPool(6);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int index = 0; index < 24; index++) {
                RedisUtil caller = index % 2 == 0 ? redisUtil : secondRedisUtil;
                String value = Integer.toString(index);
                tasks.add(() -> caller.setIfAbsent(key, value, Duration.ofMinutes(1)));
            }
            long winners = 0;
            for (var result : executor.invokeAll(tasks, 10, TimeUnit.SECONDS)) {
                if (result.get()) {
                    winners++;
                }
            }
            assertThat(winners).isEqualTo(1);
            assertThat(redisUtil.getExpire(key)).isBetween(1L, 60L);
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * 并发计数不丢更新且后续递增不会续长原过期窗口
     */
    @Test
    void incrementsAreAtomicAndKeepTheOriginalWindow() throws Exception {
        String key = ownedKey();
        assertThat(redisUtil.increment(key, 1, Duration.ofMinutes(1))).isEqualTo(1);
        var executor = Executors.newFixedThreadPool(6);
        try {
            List<Callable<Long>> tasks = new ArrayList<>();
            for (int index = 0; index < 24; index++) {
                RedisUtil caller = index % 2 == 0 ? redisUtil : secondRedisUtil;
                tasks.add(() -> caller.increment(key, 1, Duration.ofMinutes(5)));
            }
            for (var result : executor.invokeAll(tasks, 10, TimeUnit.SECONDS)) {
                result.get();
            }
            assertThat(redisUtil.get(key)).isEqualTo("25");
            assertThat(redisUtil.getExpire(key)).isBetween(1L, 60L);
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * 无效键与过期参数及时失败，格式错误的缓存不能伪装成未命中
     */
    @Test
    void invalidArgumentsAndBrokenJsonFailExplicitly() {
        String key = ownedKey();
        assertThatThrownBy(() -> redisUtil.set(" ", "value", Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redisUtil.set(key, "value", Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        redisUtil.set(key, "broken-json", Duration.ofMinutes(1));
        assertThatThrownBy(() -> redisUtil.getJson(key, CacheEntry.class)).isInstanceOf(RuntimeException.class);
    }

    /**
     * 一次性值跨实例消费仅一胜者，错误上限及新挑战重置均由 Redis 原子维护
     */
    @Test
    void singleUseValuesEnforceOneWinnerAttemptsAndReplacement() throws Exception {
        String key = ownedKey();
        ownedKeys.add(key + ":attempts");
        redisUtil.setSingleUse(key, "first", Duration.ofMinutes(1));
        assertThat(secondRedisUtil.consumeSingleUse(key, "wrong", 2)).isFalse();
        assertThat(redisUtil.getExpire(key + ":attempts")).isBetween(1L, 60L);
        assertThat(redisUtil.consumeSingleUse(key, "wrong", 2)).isFalse();
        assertThat(secondRedisUtil.consumeSingleUse(key, "first", 2)).isFalse();
        redisUtil.setSingleUse(key, "second", Duration.ofMinutes(1));
        assertThat(redisUtil.consumeSingleUse(key, "wrong", 2)).isFalse();
        secondRedisUtil.setSingleUse(key, "third", Duration.ofMinutes(1));
        assertThat(redisUtil.exists(key + ":attempts")).isFalse();
        assertThat(redisUtil.deleteIfEqual(key, "second")).isFalse();
        var executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int index = 0; index < 12; index++) {
                RedisUtil caller = index % 2 == 0 ? redisUtil : secondRedisUtil;
                tasks.add(() -> caller.consumeSingleUse(key, "third", 2));
            }
            long winners = 0;
            for (var result : executor.invokeAll(tasks, 10, TimeUnit.SECONDS)) {
                if (result.get()) {
                    winners++;
                }
            }
            assertThat(winners).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
        redisUtil.setSingleUse(key, "expired", Duration.ofMillis(1));
        Thread.sleep(30);
        assertThat(secondRedisUtil.consumeSingleUse(key, "expired", 2)).isFalse();
    }

    /**
     * 分配本测试独占的 Redis 键
     */
    private String ownedKey() {
        String key = "shiwu-mall:common:test-redis-util:" + UUID.randomUUID();
        ownedKeys.add(key);
        return key;
    }

    /**
     * 验证 JSON 还原的普通缓存对象
     */
    @Data
    public static class CacheEntry {

        /**
         * 商品名称
         */
        private String name;

        /**
         * 商品数量
         */
        private int quantity;
    }
}
