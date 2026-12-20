package com.shiwu.mall.member.constant;

/**
 * 会员模块 Redis 键前缀和功能键
 */
public final class RedisKeyConstant {

    /**
     * 会员模块 Redis 键前缀
     */
    public static final String PREFIX = "shiwu-mall:member:";

    /**
     * 会员账号相关键前缀
     */
    public static final String ACCOUNT = PREFIX + "account";

    /**
     * 会员业务相关键前缀
     */
    public static final String PROFILE = PREFIX + "profile";

    /**
     * 禁止创建常量类实例
     */
    private RedisKeyConstant() {
    }
}
