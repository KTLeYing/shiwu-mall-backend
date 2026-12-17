package com.shiwu.mall.common.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.stereotype.Service;

/**
 * 按身份域清理账号全部索引会话且保留版本校验兜底
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionRevocationService {

    @Qualifier("adminSessionRepository")
    private final RedisIndexedSessionRepository adminSessionRepository;

    @Qualifier("h5SessionRepository")
    private final RedisIndexedSessionRepository h5SessionRepository;

    /**
     * 提交后尽力清理并避免输出原始会话标识
     */
    public void revoke(String realm, String accountId) {
        RedisIndexedSessionRepository sessionRepository = "ADMIN".equals(realm) ? adminSessionRepository : h5SessionRepository;
        try {
            sessionRepository.findByPrincipalName(realm + ":" + accountId).keySet().forEach(sessionRepository::deleteById);
        } catch (RuntimeException exception) {
            log.error("[会话处理]账号旧会话清理失败, realm={}, accountId={}, errorType={}",
                    realm, accountId, exception.getClass().getSimpleName());
        }
    }
}
