package com.shiwu.mall.inventory.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * InventoryAdjustRequest业务数据
 */
@Data
public class InventoryAdjustRequest {

    /**
     * 规格标识
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String skuId;

    /**
     * 可用库存增量
     */
    @NotNull
    private Integer quantity;

    /**
     * 调整原因
     */
    @NotBlank
    @Size(max = 256)
    private String reason;

}
