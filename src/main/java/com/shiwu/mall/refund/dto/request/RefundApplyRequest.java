package com.shiwu.mall.refund.dto.request;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

/**
 * 会员整单退款申请参数
 */
@Data
public class RefundApplyRequest {

    /**
     * 订单标识，以字符串传输
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    private String orderId;

    /**
     * 申请原因，最多二百五十六字
     */
    @NotBlank
    @Size(max = 256)
    private String reason;

}
