package com.shiwu.mall.operations.dto.vo;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 后台专题详情与列表数据
 */
@Data
public class TopicVO {

    /**
     * 专题ID，以字符串传输
     */
    private String id;

    /**
     * 标题，最多64字
     */
    private String title;

    /**
     * 简介，最多512字
     */
    private String description;

    /**
     * 封面图片ID
     */
    private String imageId;

    /**
     * 状态，1启用0禁用
     */
    private Integer status;

    /**
     * 升序排序值
     */
    private Integer sortOrder;

    /**
     * UTC开始时间，包含此时刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startsAt;

    /**
     * UTC结束时间，不包含此时刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endsAt;

    /**
     * 编辑版本
     */
    private Integer version;

    /**
     * 按顺序排列的1至50个商品ID
     */
    private List<String> productIds;

    /**
     * 管理端封面预览地址
     */
    private String imageUrl;

    /**
     * 状态中文描述
     */
    private String statusDesc;

    /**
     * 后台关联商品选项
     */
    private List<TopicProductVO> products;

    /**
     * UTC创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * UTC更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

}

