package com.shiwu.mall.inventory.entity;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * InventoryReservation业务数据
 */
@Data
public class InventoryReservation {

    /**
     * 记录标识，以字符串返回
     */
    private String id;

    /**
     * 关联订单标识，以字符串返回
     */
    private String orderId;

    /**
     * 规格标识，以字符串返回
     */
    private String skuId;

    /**
     * 商品标识，以字符串返回
     */
    private String productId;

    /**
     * 订单或预占状态编码
     */
    private String status;

    /**
     * 购买或变更数量
     */
    private Integer quantity;

}
