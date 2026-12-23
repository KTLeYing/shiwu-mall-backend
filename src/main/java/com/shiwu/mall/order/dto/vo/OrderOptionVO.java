package com.shiwu.mall.order.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderOptionVO业务数据
 */
@Data
public class OrderOptionVO {

    /**
     * 状态编码
     */
    private String code;

    /**
     * 中文说明
     */
    private String desc;

}
