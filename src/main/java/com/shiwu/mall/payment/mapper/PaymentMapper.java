package com.shiwu.mall.payment.mapper;

import com.shiwu.mall.payment.dto.vo.PaymentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 支付记录查询和追加，调用者先持有订单行锁
 */
@Mapper
public interface PaymentMapper {

    /**
     * 当前读最近一次尝试，避免复用外层事务历史快照
     */
    PaymentVO latest(@Param("orderId") String orderId);

    /**
     * 当前读唯一成功记录
     */
    PaymentVO success(@Param("orderId") String orderId);

    /**
     * 追加支付尝试及四个审计字段
     */
    int insert(@Param("payment") PaymentVO payment, @Param("memberId") String memberId);
}
