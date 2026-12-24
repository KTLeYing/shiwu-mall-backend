package com.shiwu.mall.refund.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 售后分页结果
 */
@Data
public class RefundPageVO {

    /**
     * 售后列表
     */
    private List<RefundVO> records;

    /**
     * 总数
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
