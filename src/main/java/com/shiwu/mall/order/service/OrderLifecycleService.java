package com.shiwu.mall.order.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.coupon.service.CouponService;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.notification.enums.NotificationTypeEnum;
import com.shiwu.mall.notification.service.NotificationEventService;
import com.shiwu.mall.order.dto.request.OrderShipRequest;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.refund.dto.vo.RefundVO;
import com.shiwu.mall.refund.exception.RefundErrorCode;
import com.shiwu.mall.refund.mapper.RefundMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 使用同一订单行锁推进发货、收货和超时关闭
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OrderLifecycleService {

    private final OrderService orderService;
    private final OrderMapper orderMapper;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final RefundMapper refundMapper;
    private final NotificationEventService notificationEventService;

    /**
     * 已发货或完成订单仅允许相同物流原样重放
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.ORDER, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.ORDER, targetIdField = "id", summary = "订单发货")
    public void ship(OrderShipRequest input, String operatorId) {
        if (input == null || input.getId() == null || !input.getId().matches("[1-9][0-9]{0,18}")
                || input.getCarrier() == null || input.getCarrier().isBlank() || input.getCarrier().length() > 64
                || input.getTrackingNo() == null || input.getTrackingNo().isBlank() || input.getTrackingNo().length() > 128) {
            throw new BusinessException(OrderErrorCode.LOGISTICS_INVALID);
        }
        OrderVO orderVO = orderService.locked(input.getId());
        RefundVO refundVO = refundMapper.byOrder(orderVO.getId(), true);
        if (refundVO != null && ("PENDING".equals(refundVO.getStatus()) || "REFUNDED".equals(refundVO.getStatus()))) {
            throw new BusinessException(RefundErrorCode.SHIPMENT_BLOCKED);
        }
        if (OrderStatusEnum.SHIPPED.getCode().equals(orderVO.getStatus()) || OrderStatusEnum.COMPLETED.getCode().equals(orderVO.getStatus())) {
            if (Objects.equals(input.getCarrier(), orderVO.getCarrier()) && Objects.equals(input.getTrackingNo(), orderVO.getTrackingNo())) {
                return;
            }
            throw new BusinessException(OrderErrorCode.LOGISTICS_CONFLICT);
        }
        orderService.transition(orderVO, OrderStatusEnum.PENDING_SHIPMENT, OrderStatusEnum.SHIPPED, operatorId);
        orderMapper.markShipped(orderVO.getId(), input.getCarrier(), input.getTrackingNo(), LocalDateTime.now(ZoneOffset.UTC), operatorId);
        orderService.operation(orderVO.getId(), "SHIP", "订单发货", operatorId);
        notificationEventService.create(orderVO, NotificationTypeEnum.SHIPMENT, "SHIPMENT:" + orderVO.getId());
        log.info("[订单履约处理]订单发货完成, orderId={}, operatorId={}", orderVO.getId(), operatorId);
    }

    /**
     * 会员只能确认自有已发货订单，完成订单重复收货幂等
     */
    @Transactional
    public void receive(String memberId, String id) {
        OrderVO orderVO = orderService.locked(id);
        if (memberId == null || !memberId.equals(orderVO.getMemberId())) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        if (OrderStatusEnum.COMPLETED.getCode().equals(orderVO.getStatus())) {
            return;
        }
        orderService.transition(orderVO, OrderStatusEnum.SHIPPED, OrderStatusEnum.COMPLETED, memberId);
        orderMapper.markReceived(id, LocalDateTime.now(ZoneOffset.UTC), memberId);
        orderService.operation(id, "RECEIVE", "会员确认收货", memberId);
        log.info("[订单履约处理]确认收货完成, orderId={}, memberId={}", id, memberId);
    }

    /**
     * 每单独立事务锁后重新检查 UTC 到期时间，重复扫描仅首个请求释放库存
     */
    @Transactional
    public boolean closeExpired(String id) {
        OrderVO orderVO = orderService.locked(id);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (!OrderStatusEnum.PENDING_PAYMENT.getCode().equals(orderVO.getStatus())
                || orderVO.getExpiresTime() == null || now.isBefore(orderVO.getExpiresTime())) {
            return false;
        }
        orderService.transition(orderVO, OrderStatusEnum.PENDING_PAYMENT, OrderStatusEnum.CLOSED, "SYSTEM");
        inventoryService.release(id, "SYSTEM");
        couponService.finish(orderVO, false, "SYSTEM");
        orderService.operation(id, "CLOSE", "支付超时关闭订单", "SYSTEM");
        log.info("[订单履约处理]超时关单完成, orderId={}", id);
        return true;
    }
}
