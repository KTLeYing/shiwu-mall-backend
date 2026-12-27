package com.shiwu.mall.inventory.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * InventoryQueryRequest业务数据
 */
@Data
public class InventoryQueryRequest {

    /**
     * 页码
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页条数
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
     * 规格标识
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}")
    private String skuId = "";

    /**
     * 是否只查询低库存的启用规格
     */
    private Boolean lowStockOnly = false;

}
