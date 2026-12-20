package com.shiwu.mall.common.constant;

/**
 * 维护公共模块 Redis 键前缀和功能键
 */
public final class RedisKeyConstant {

    /**
     * 项目名称
     */
    public static final String PROJECT_NAME = "shiwu-mall";

    /**
     * 公共模块名称
     */
    public static final String MODULE_NAME = "common";

    /**
     * 公共模块 Redis 键前缀
     */
    public static final String PREFIX = PROJECT_NAME + ":" + MODULE_NAME + ":";

    /**
     * Session 仓库键前缀
     */
    public static final String SESSION_PREFIX = PREFIX + "session";

    /**
     * 登录限流键前缀
     */
    public static final String LOGIN_PREFIX = PREFIX + "login";

    /**
     * 禁止创建常量类实例
     */
    private RedisKeyConstant() {
    }
}
