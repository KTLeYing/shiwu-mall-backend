package com.shiwu.mall.order.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderQueryRequest业务数据
 */
@Data
public class OrderQueryRequest {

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
     * 订单状态
     */
    @Pattern(regexp = "^$|PENDING_PAYMENT|PENDING_SHIPMENT|SHIPPED|COMPLETED|CANCELLED|CLOSED")
    private String status = "";

    /**
     * 订单编号
     */
    @Size(max = 64)
    private String orderNo = "";

    /**
     * 会员标识
     */
    @Pattern(regexp = "^$|[1-9][0-9]{0,18}")
    private String memberId = "";

    /**
     * 查询时间边界，UTC
     */
    @org.springframework.format.annotation.DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    /**
     * 查询时间边界，UTC
     */
    @org.springframework.format.annotation.DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

}
