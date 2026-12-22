package com.shiwu.mall.product.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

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

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
