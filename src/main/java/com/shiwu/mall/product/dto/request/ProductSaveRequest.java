package com.shiwu.mall.product.dto.request;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保存单规格商品、默认 SKU 和有序图片
 */
@Data
public class ProductSaveRequest {

    /**
     * 商品标识，新增时为空
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

    /**
     * 商品所属分类
     */
    @NotBlank(message = "请选择关联对象")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String categoryId;

    /**
     * 商品名称
     */
    @NotBlank(message = "商品名称必填")
    @Size(max = 128)
    private String name;

    /**
     * 商品简短描述
     */
    @Size(max = 256)
    private String subtitle = "";

    /**
     * 纯文本商品详情，由前端安全展示
     */
    @NotBlank(message = "商品详情必填")
    @Size(max = 16000)
    private String description;

    /**
     * 默认 SKU 售价，单位分
     */
    @Min(1)
    @Max(1000000000)
    private Integer price;

    /**
     * 默认 SKU 可用库存
     */
    @Min(0)
    @Max(1000000000)
    private Integer stock = 0;

    /**
     * 有序规格维度，省略时兼容原单规格请求
     */
    private List<ProductSpecificationRequest> specifications;

    /**
     * 独立规格组合，省略时使用原售价和库存
     */
    private List<ProductSkuRequest> skus;

    /**
     * 服务层归一化后的规格定义
     */
    @JsonIgnore
    private String specificationsJson;

    /**
     * 商品状态编码，由后端枚举维护
     */
    @NotBlank
    @Pattern(regexp = "ON_SALE|OFF_SALE")
    private String status = "OFF_SALE";

    /**
     * 是否首页推荐，1：是，0：否
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer recommended = 0;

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

    /**
     * 有序图片标识，第一张为封面，最多 10 张
     */
    @NotNull(message = "请上传商品图片")
    @Size(min = 1, max = 10, message = "商品图片必须为 1 至 10 张")
    private List<@NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String> imageIds;
}
