package com.shiwu.mall.refund.dto.request;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 后台售后分页筛选
 */
@Data
public class RefundQueryRequest {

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
     * 订单编号
     */
    @Size(max = 64)
    private String orderNo = "";

    /**
     * 售后状态
     */
    @Pattern(regexp = "^$|PENDING|REJECTED|REFUNDED")
    private String status = "";

}
