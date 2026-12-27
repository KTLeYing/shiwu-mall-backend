package com.shiwu.mall.inventory.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;


/**
 * InventoryVO业务数据
 */
@Data
public class InventoryVO {

    /**
     * 规格标识，以字符串返回
     */
    private String skuId;

    /**
     * 规格展示名称，订单返回下单时的快照
     */
    private String skuName;

    /**
     * 商品标识，以字符串返回
     */
    private String productId;

    /**
     * 商品名称快照
     */
    private String name;

    /**
     * 当前可用库存数量
     */
    private Integer stock;

    /**
     * 当前订单预占库存数量
     */
    private Integer reservedStock;

    /**
     * 预警阈值，未配置时为 0
     */
    private Integer warningThreshold;

    /**
     * 是否启用预警
     */
    private Boolean warningEnabled;

    /**
     * 预警编辑版本，未配置时为 0
     */
    private Integer warningVersion;

    /**
     * 当前启用规格是否处于低库存状态
     */
    private Boolean lowStock;

    /**
     * 创建时间，数据库UTC时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间，数据库UTC时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

}
