package com.shiwu.mall.refund.dto.request;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 后台退款审核参数
 */
@Data
public class RefundReviewRequest {

    /**
     * 售后标识，以字符串传输
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String id;

    /**
     * 是否同意退款
     */
    @NotNull
    private Boolean approved;

    /**
     * 本次申请轮次，重申请后递增，用于拒绝上一轮审核的延迟重试
     */
    @NotNull
    @Min(0)
    private Integer version;

    /**
     * 审核说明，必填且最多二百五十六字
     */
    @NotBlank
    @Size(max = 256)
    private String reviewReason;

}
