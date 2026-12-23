package com.shiwu.mall.order.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderIdRequest业务数据
 */
@Data
public class OrderIdRequest {

    /**
     * 订单标识
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String id;

}
