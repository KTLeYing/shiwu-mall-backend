package com.shiwu.mall.admin.constant;

/**
 * 维护管理模块 Redis 键前缀和功能键
 */
public final class RedisKeyConstant {

    /**
     * 管理模块 Redis 键前缀
     */
    public static final String PREFIX = "shiwu-mall:admin:";

    /**
     * 管理员账号相关键前缀
     */
    public static final String ACCOUNT = PREFIX + "account";

    /**
     * 管理模块权限相关键前缀
     */
    public static final String PERMISSION = PREFIX + "permission";

    /**
     * 禁止创建常量类实例
     */
    private RedisKeyConstant() {
    }
}
