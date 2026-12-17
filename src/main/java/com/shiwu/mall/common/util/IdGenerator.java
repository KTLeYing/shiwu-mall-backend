package com.shiwu.mall.common.util;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;

/**
 * 统一生成 Long 类型的雪花算法主键
 */
public final class IdGenerator {

    /**
     * 禁止实例化工具类
     */
    private IdGenerator() {
    }

    /**
     * 复用 MyBatis-Plus 的共享雪花生成器分配主键
     *
     * @return 雪花算法生成的主键 ID
     */
    public static Long nextId() {
        return IdWorker.getId();
    }
}
