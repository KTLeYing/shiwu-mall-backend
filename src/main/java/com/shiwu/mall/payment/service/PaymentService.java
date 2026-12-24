package com.shiwu.mall.payment.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.coupon.service.CouponService;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.payment.config.MockPaymentPolicy;
import com.shiwu.mall.payment.dto.request.MockPaymentRequest;
import com.shiwu.mall.payment.dto.vo.PaymentConfigVO;
import com.shiwu.mall.payment.dto.vo.PaymentVO;
import com.shiwu.mall.payment.enums.PaymentStatusEnum;
import com.shiwu.mall.payment.exception.PaymentErrorCode;
import com.shiwu.mall.payment.mapper.PaymentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单行锁裁决模拟支付与取消、超时关闭，成功只确认一次预占
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentService {

    private final OrderService orderService;
    private final OrderMapper orderMapper;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final PaymentMapper paymentMapper;
    private final MockPaymentPolicy mockPaymentPolicy;

    /**
     * 返回经过环境限制后的实际能力开关
     */
    public PaymentConfigVO config() {
        PaymentConfigVO configVO = new PaymentConfigVO();
        configVO.setMockEnabled(mockPaymentPolicy.enabled());
        return configVO;
    }

    /**
     * 模拟失败可重试，支付后任何重放均返回已有成功记录，到期请求由关单任务处理
     */
    @Transactional
    public PaymentVO mock(String memberId, MockPaymentRequest input) {
        if (!mockPaymentPolicy.enabled()) {
            throw new BusinessException(PaymentErrorCode.MOCK_DISABLED);
        }
        if (input == null || input.getOrderId() == null || !input.getOrderId().matches("[1-9][0-9]{0,18}")
                || input.getSuccess() == null) {
            throw new BusinessException(PaymentErrorCode.INVALID_REQUEST);
        }
        OrderVO orderVO = owned(orderService.locked(input.getOrderId()), memberId);
        if (OrderStatusEnum.PENDING_SHIPMENT.getCode().equals(orderVO.getStatus())
                || OrderStatusEnum.SHIPPED.getCode().equals(orderVO.getStatus())
                || OrderStatusEnum.COMPLETED.getCode().equals(orderVO.getStatus())) {
            PaymentVO successVO = paymentMapper.success(orderVO.getId());
            if (successVO == null) {
                throw new BusinessException(PaymentErrorCode.RECORD_CONFLICT);
            }
            return decorate(successVO);
        }
        if (!OrderStatusEnum.PENDING_PAYMENT.getCode().equals(orderVO.getStatus())) {
            throw new BusinessException(PaymentErrorCode.STATE_CONFLICT);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (orderVO.getExpiresTime() == null || !now.isBefore(orderVO.getExpiresTime())) {
            // 拒绝超时支付但不在将抛异常的事务内释放，避免关闭状态被回滚
            throw new BusinessException(PaymentErrorCode.ORDER_EXPIRED);
        }
        PaymentStatusEnum status = input.getSuccess() ? PaymentStatusEnum.SUCCESS : PaymentStatusEnum.FAILED;
        PaymentVO paymentVO = new PaymentVO();
        paymentVO.setId(Long.toString(IdGenerator.nextId()));
        paymentVO.setOrderId(orderVO.getId());
        paymentVO.setAmount(orderVO.getPayAmount());
        paymentVO.setStatus(status.getCode());
        paymentVO.setCreateTime(now);
        paymentVO.setUpdateTime(now);
        if (input.getSuccess()) {
            orderService.transition(orderVO, OrderStatusEnum.PENDING_PAYMENT, OrderStatusEnum.PENDING_SHIPMENT, memberId);
            inventoryService.confirm(orderVO.getId(), memberId);
            couponService.finish(orderVO, true, memberId);
            orderMapper.markPaid(orderVO.getId(), now, memberId);
        }
        try {
            paymentMapper.insert(paymentVO, memberId);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(PaymentErrorCode.RECORD_CONFLICT);
        }
        orderService.operation(orderVO.getId(), input.getSuccess() ? "PAY_SUCCESS" : "PAY_FAILED", status.getDesc(), memberId);
        log.info("[模拟支付处理]记录支付结果, orderId={}, memberId={}, status={}", orderVO.getId(), memberId, status.getCode());
        return decorate(paymentVO);
    }

    /**
     * 校验会员归属后读取最近尝试，没有尝试时返回空
     */
    @Transactional
    public PaymentVO result(String memberId, String orderId) {
        owned(orderService.locked(orderId), memberId);
        return decorate(paymentMapper.latest(orderId));
    }

    private OrderVO owned(OrderVO orderVO, String memberId) {
        if (memberId == null || !memberId.equals(orderVO.getMemberId())) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        return orderVO;
    }

    private PaymentVO decorate(PaymentVO paymentVO) {
        if (paymentVO != null) {
            paymentVO.setStatusDesc(PaymentStatusEnum.valueOf(paymentVO.getStatus()).getDesc());
        }
        return paymentVO;
    }
}
