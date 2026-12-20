package com.shiwu.mall.product.entity;

import lombok.Data;

/**
 * 保存共享数据库中的商品图片内容，存储实现后续可替换为对象存储
 */
@Data
public class ProductImage {

    /**
     * 雪花图片标识
     */
    private String id;

    /**
     * 服务端识别并重新编码后的图片 MIME 类型
     */
    private String contentType;

    /**
     * 图片二进制内容，不参与 JSON 响应和业务日志
     */
    private byte[] content;
}
