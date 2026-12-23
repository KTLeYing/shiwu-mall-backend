package com.shiwu.mall.order.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderItemRequest业务数据
 */
@Data
public class OrderItemRequest {

    /**
     * 规格标识
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String skuId;

    /**
     * 购买数量
     */
    @NotNull
    @Min(1)
    @Max(99)
    private Integer quantity;

}
