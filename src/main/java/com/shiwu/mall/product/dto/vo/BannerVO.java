package com.shiwu.mall.product.dto.vo;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 返回首页轮播配置
 */
@Data
public class BannerVO {

    /**
     * 轮播图标识
     */
    private String id;

    /**
     * 轮播图标题
     */
    private String title;

    /**
     * 图片标识
     */
    private String imageId;

    /**
     * 图片访问地址
     */
    private String imageUrl;

    /**
     * 关联商品标识，空值表示无跳转
     */
    private String productId;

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
