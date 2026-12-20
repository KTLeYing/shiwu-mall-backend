package com.shiwu.mall.product.dto.vo;

import lombok.Data;

/**
 * 返回上传图片标识和访问地址
 */
@Data
public class ImageVO {

    /**
     * 图片标识
     */
    private String id;

    /**
     * 当前端访问地址
     */
    private String url;
}
