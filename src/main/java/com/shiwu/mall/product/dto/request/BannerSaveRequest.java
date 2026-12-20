package com.shiwu.mall.product.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 保存首页轮播图及关联商品
 */
@Data
public class BannerSaveRequest {

    /**
     * 轮播图标识，新增为空
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 轮播图标题
     */
    @NotBlank(message = "轮播标题必填")
    @Size(max = 128)
    private String title;

    /**
     * 轮播图片标识
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String imageId;

    /**
     * 跳转商品标识，空值表示不跳转
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String productId = "";

    /**
     * 状态，1：启用，0：停用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status = 1;

    /**
     * 排序值，数字越小越靠前
     */
    @NotNull
    @Min(0)
    @Max(1000000)
    private Integer sortOrder = 0;

    /**
     * 编辑版本号，修改时用于检测并发冲突
     */
    @NotNull
    @Min(0)
    private Integer version = 0;
}
