package com.shiwu.mall.product.dto.request;

import lombok.Data;
import jakarta.validation.constraints.*;
/**
 * 查询商品列表并限制分页和排序参数
 */
@Data
public class ProductQueryRequest {

    /**
     * 页码，从 1 开始
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页条数，最多 100 条
     */
    @NotNull
    @Min(1)
    @Max(100)
    private Integer pageSize = 20;

    /**
     * 商品名称关键词
     */
    @Size(max = 128)
    private String keyword = "";

    /**
     * 分类标识，空值表示全部
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String categoryId = "";

    /**
     * 后台商品状态筛选
     */
    @Pattern(regexp = "^$|ON_SALE|OFF_SALE")
    private String status = "";

    /**
     * 排序编码，NEWEST、PRICE_ASC 或 PRICE_DESC
     */
    @Pattern(regexp = "NEWEST|PRICE_ASC|PRICE_DESC")
    private String sort = "NEWEST";

    /**
     * 最低价格，单位分
     */
    @Min(0)
    @Max(1000000000)
    private Integer minPrice;

    /**
     * 最高价格，单位分
     */
    @Min(0)
    @Max(1000000000)
    private Integer maxPrice;

    /**
     * 仅查询首页推荐商品
     */
    private Boolean recommended = false;
}
