package com.shiwu.mall.refund.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 售后状态选项
 */
@Data
public class RefundOptionVO {

    /**
     * 状态编码
     */
    private String code;

    /**
     * 状态中文说明
     */
    private String desc;

}
