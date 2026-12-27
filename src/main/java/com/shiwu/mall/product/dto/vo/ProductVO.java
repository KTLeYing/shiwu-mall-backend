package com.shiwu.mall.product.dto.vo;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

/**
 * 返回商品及默认 SKU 的展示信息
 */
@Data
public class ProductVO {

    /**
     * 商品标识
     */
    private String id;

    /**
     * 分类标识
     */
    private String categoryId;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 商品名称
     */
    private String name;

    /**
     * 商品简短描述
     */
    private String subtitle;

    /**
     * 商品纯文本详情
     */
    private String description;

    /**
     * 默认 SKU 标识
     */
    private String skuId;

    /**
     * 售价，单位分
     */
    private Integer price;

    /**
     * 当前库存
     */
    private Integer stock;

    /**
     * 启用规格最高售价，单位分
     */
    private Integer maxPrice;

    /**
     * 启用规格可用库存合计，使用长整型防止汇总溢出
     */
    private Long totalStock;

    /**
     * 有序规格维度
     */
    private List<ProductSpecificationVO> specifications = List.of();

    /**
     * 商品规格，H5 仅包含启用行
     */
    private List<ProductSkuVO> skus = List.of();

    /**
     * 内部保存的规格定义 JSON
     */
    @JsonIgnore
    private String specificationsJson;

    /**
     * 交易读取的实际规格名称
     */
    @JsonIgnore
    private String skuName;

    /**
     * 交易读取的实际规格状态
     */
    @JsonIgnore
    private Integer skuStatus;

    /**
     * 上下架编码
     */
    private String status;

    /**
     * 状态中文名称
     */
    private String statusDesc;

    /**
     * 是否首页推荐
     */
    private Integer recommended;

    /**
     * 排序值
     */
    private Integer sortOrder;

    /**
     * 编辑版本号
     */
    private Integer version;

    /**
     * 封面图片标识
     */
    private String coverId;

    /**
     * 封面访问地址
     */
    private String coverUrl;

    /**
     * 按顺序返回的商品图片
     */
    private List<ImageVO> images = List.of();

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
