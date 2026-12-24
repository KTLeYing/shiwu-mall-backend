package com.shiwu.mall.refund.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 售后操作历史
 */
@Data
public class RefundOperationVO {

    /**
     * 操作标识，以字符串返回
     */
    private String id;

    /**
     * 操作编码
     */
    private String action;

    /**
     * 中文操作说明
     */
    private String description;

    /**
     * 操作者标识
     */
    private String operatorId;

    /**
     * 操作时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

}
