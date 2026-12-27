package com.shiwu.mall.product.dto.vo;

import lombok.Data;

/**
 * 返回单项商品批量操作结果
 */
@Data
public class ProductBatchResultVO {

    /**
     * 商品标识
     */
    private String id;

    /**
     * 业务结果码，0 表示成功
     */
    private int code;

    /**
     * 安全的操作结果说明
     */
    private String message;
}
