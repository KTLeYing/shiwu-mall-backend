package com.shiwu.mall.common.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

/**
 * 按身份域清理账号全部索引会话且保留版本校验兜底
 */
@Slf4j
@Service
public class SessionRevocationService {

    private final RedisIndexedSessionRepository admin;

    private final RedisIndexedSessionRepository h5;

    /**
     * 绑定两个独立会话仓库
     */
    public SessionRevocationService(@Qualifier("adminSessionRepository") RedisIndexedSessionRepository admin,
            @Qualifier("h5SessionRepository") RedisIndexedSessionRepository h5) {
        this.admin = admin;
        this.h5 = h5;
    }

    /**
     * 提交后尽力清理并避免输出原始会话标识
     */
    public void revoke(String realm, String accountId) {
        RedisIndexedSessionRepository repository = "ADMIN".equals(realm) ? admin : h5;
        try {
            repository.findByPrincipalName(realm + ":" + accountId).keySet().forEach(repository::deleteById);
        } catch (RuntimeException exception) {
            log.error("[会话处理]账号旧会话清理失败, realm={}, accountId={}, errorType={}",
                    realm, accountId, exception.getClass().getSimpleName());
        }
    }
}
