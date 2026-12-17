package com.shiwu.mall.common.security.dto;

import java.util.List;
import lombok.Data;

/**
 * 返回当前管理员可见的菜单节点
 */
@Data
public class MenuResponse {

    private String id;

    private String name;

    private String routeName;

    private String routePath;

    private List<MenuResponse> children;
}
