package com.shiwu.mall.payment.dto.vo;

import lombok.Data;

/**
 * 当前环境可使用的模拟支付能力
 */
@Data
public class PaymentConfigVO {

    /**
     * 仅开发或测试环境且显式打开时为真
     */
    private boolean mockEnabled;
}
