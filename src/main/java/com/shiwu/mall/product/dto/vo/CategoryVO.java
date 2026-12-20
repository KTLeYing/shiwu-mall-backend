package com.shiwu.mall.product.dto.vo;

import lombok.Data;

/**
 * 返回分类信息与编辑版本
 */
@Data
public class CategoryVO {

    /**
     * 分类标识
     */
    private String id;

    /**
     * 父分类标识，0 为顶级
     */
    private String parentId;

    /**
     * 分类名称
     */
    private String name;

    /**
     * 启停状态
     */
    private Integer status;

    /**
     * 排序值
     */
    private Integer sortOrder;

    /**
     * 编辑版本号
     */
    private Integer version;
}
