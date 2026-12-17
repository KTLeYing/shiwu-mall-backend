package com.shiwu.mall.common.security;

import java.io.Serializable;
import java.security.Principal;
import java.time.Instant;
import java.util.List;

import lombok.Data;

/**
 * 保存不含凭证的稳定会话身份快照
 */
@Data
public class SessionPrincipal implements Principal, Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String realm;

    private String username;

    private String displayName;

    private long authVersion;

    private Instant loginAt;

    private List<String> roleCodes = List.of();

    private List<String> permissionCodes = List.of();

    /**
     * 为仓库用户索引提供账号标识
     */
    @Override
    public String getName() {
        return realm + ":" + id;
    }
}
