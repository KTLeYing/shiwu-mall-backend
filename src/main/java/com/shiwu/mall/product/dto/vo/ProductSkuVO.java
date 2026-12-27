package com.shiwu.mall.product.dto.vo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

/**
 * 返回独立规格的价格、库存和状态
 */
@Data
public class ProductSkuVO {

    /**
     * 规格标识，以字符串返回
     */
    private String id;

    /**
     * 规格展示名称
     */
    private String name;

    /**
     * 按维度顺序排列的规格值
     */
    private List<String> specValues = List.of();

    /**
     * 售价，单位分
     */
    private Integer price;

    /**
     * 可用库存
     */
    private Integer stock;

    /**
     * 订单预占库存
     */
    private Integer reservedStock;

    /**
     * 状态，1：启用，0：停用
     */
    private Integer status;

    /**
     * 状态中文说明
     */
    private String statusDesc;

    /**
     * 是否属于当前维度定义，后台编辑排除已替换的历史组合
     */
    private Boolean currentDefinition;

    /**
     * 数据库组合唯一键，不对外返回
     */
    @JsonIgnore
    private String specKey;

    /**
     * 数据库存储的规格值，不对外返回
     */
    @JsonIgnore
    private String specValuesJson;
}
