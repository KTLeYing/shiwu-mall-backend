package com.shiwu.mall.inventory.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * InventoryLogVO业务数据
 */
@Data
public class InventoryLogVO {

    /**
     * 记录标识，以字符串返回
     */
    private String id;

    /**
     * 规格标识，以字符串返回
     */
    private String skuId;

    /**
     * 关联订单标识，以字符串返回
     */
    private String orderId;

    /**
     * 业务操作动作编码
     */
    private String action;

    /**
     * 动作中文说明
     */
    private String actionDesc;

    /**
     * 库存调整或变更原因
     */
    private String reason;

    /**
     * 操作人标识，以字符串返回
     */
    private String operatorId;

    /**
     * 购买或变更数量
     */
    private Integer quantity;

    /**
     * 当前可用库存数量
     */
    private Integer stock;

    /**
     * 当前订单预占库存数量
     */
    private Integer reservedStock;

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
