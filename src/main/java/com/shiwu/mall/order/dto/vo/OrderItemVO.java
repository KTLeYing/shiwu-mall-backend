package com.shiwu.mall.order.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderItemVO业务数据
 */
@Data
public class OrderItemVO {

    /**
     * 记录标识，以字符串返回
     */
    private String id;

    /**
     * 商品标识，以字符串返回
     */
    private String productId;

    /**
     * 规格标识，以字符串返回
     */
    private String skuId;

    /**
     * 商品名称快照
     */
    private String name;

    /**
     * 商品图片快照标识
     */
    @JsonIgnore
    private String imageId;

    /**
     * 当前端受归属校验的历史图片地址
     */
    private String coverUrl;

    /**
     * 单价，单位分
     */
    private Long price;

    /**
     * 购买或变更数量
     */
    private Integer quantity;

    /**
     * 行金额，单位分
     */
    private Long amount;

}
