package com.shiwu.mall.order.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderPageVO业务数据
 */
@Data
public class OrderPageVO {

    /**
     * 分页记录
     */
    private List<OrderVO> records;

    /**
     * 总记录数
     */
    private long total;

    /**
     * 页码
     */
    private int page;

    /**
     * 每页条数
     */
    private int pageSize;

}
