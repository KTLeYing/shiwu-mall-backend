package com.shiwu.mall.product.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 保存商品分类的基础信息
 */
@Data
public class CategorySaveRequest {

    /**
     * 分类标识，新增时为空
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 父分类标识，0 表示顶级分类
     */
    @NotBlank
    @Pattern(regexp = "0|[1-9][0-9]{0,18}")
    private String parentId = "0";

    /**
     * 分类名称
     */
    @NotBlank(message = "分类名称必填")
    @Size(max = 64)
    private String name;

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
