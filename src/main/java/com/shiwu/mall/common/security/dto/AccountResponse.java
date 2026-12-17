package com.shiwu.mall.common.security.dto;

import java.util.List;
import lombok.Data;

/**
 * 返回管理员列表中的账号信息
 */
@Data
public class AccountResponse {

    private String id;

    private String username;

    private String displayName;

    private Integer status;

    private List<String> roleCodes;
}
