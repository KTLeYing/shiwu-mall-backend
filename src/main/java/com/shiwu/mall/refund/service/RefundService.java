package com.shiwu.mall.refund.service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.notification.enums.NotificationTypeEnum;
import com.shiwu.mall.notification.service.NotificationEventService;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.service.OrderService;
import com.shiwu.mall.payment.config.MockPaymentPolicy;
import com.shiwu.mall.refund.dto.request.RefundApplyRequest;
import com.shiwu.mall.refund.dto.request.RefundQueryRequest;
import com.shiwu.mall.refund.dto.request.RefundReviewRequest;
import com.shiwu.mall.refund.dto.vo.RefundOptionVO;
import com.shiwu.mall.refund.dto.vo.RefundPageVO;
import com.shiwu.mall.refund.dto.vo.RefundVO;
import com.shiwu.mall.refund.enums.RefundStatusEnum;
import com.shiwu.mall.refund.exception.RefundErrorCode;
import com.shiwu.mall.refund.mapper.RefundMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以订单、售后、商品、规格、预占锁序处理整单退款，所有状态与库存同事务
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RefundService {

    private final OrderService orderService;
    private final RefundMapper refundMapper;
    private final InventoryService inventoryService;
    private final MockPaymentPolicy mockPaymentPolicy;
    private final NotificationEventService notificationEventService;

    /**
     * 仅本人已付款未发货订单可申请，同原因重放幂等，拒绝后可重新申请
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String apply(String memberId, RefundApplyRequest input) {
        if (input == null || !validId(input.getOrderId()) || !validReason(input.getReason())) {
            throw new BusinessException(RefundErrorCode.INVALID_REQUEST);
        }
        OrderVO orderVO = owned(orderService.locked(input.getOrderId()), memberId);
        requireRefundable(orderVO);
        String reason = input.getReason().trim();
        // 订单锁已序列化同单申请，缺失记录不取间隙锁，避免不同订单首次插入互相等待
        RefundVO existing = refundMapper.byOrder(orderVO.getId(), false);
        if (existing != null) {
            existing = refundMapper.byOrder(orderVO.getId(), true);
        }
        if (existing != null && (RefundStatusEnum.PENDING.getCode().equals(existing.getStatus())
                || RefundStatusEnum.REFUNDED.getCode().equals(existing.getStatus()))) {
            if (!reason.equals(existing.getReason())) {
                throw new BusinessException(RefundErrorCode.REQUEST_CONFLICT);
            }
            return existing.getId();
        }
        if (existing != null && !RefundStatusEnum.REJECTED.getCode().equals(existing.getStatus())) {
            throw new BusinessException(RefundErrorCode.STATE_CONFLICT);
        }
        String refundId;
        if (existing == null) {
            RefundVO refundVO = new RefundVO();
            refundId = newId();
            refundVO.setId(refundId);
            refundVO.setOrderId(orderVO.getId());
            refundVO.setOrderNo(orderVO.getOrderNo());
            refundVO.setMemberId(memberId);
            refundVO.setAmount(orderVO.getPayAmount());
            refundVO.setReason(reason);
            try {
                changed(refundMapper.insert(refundVO, memberId));
            } catch (DuplicateKeyException exception) {
                throw new BusinessException(RefundErrorCode.REQUEST_CONFLICT);
            }
        } else {
            refundId = existing.getId();
            changed(refundMapper.reapply(refundId, reason, memberId));
        }
        operation(refundId, existing == null ? "APPLY" : "REAPPLY", (existing == null ? "会员申请退款：" : "会员重新申请退款：") + reason, memberId);
        orderService.operation(orderVO.getId(), "REFUND_APPLY", "会员申请整单退款", memberId);
        log.info("[售后退款处理]申请退款完成, orderId={}, refundId={}, memberId={}", orderVO.getId(), refundId, memberId);
        return refundId;
    }

    /**
     * 即使没有售后单也先验证订单归属，防止借空结果探测他人订单
     */
    @Transactional
    public RefundVO byOrder(String memberId, String orderId) {
        owned(orderService.locked(orderId), memberId);
        return decorate(refundMapper.byOrder(orderId, false));
    }

    /**
     * 同结果同说明审核重放幂等，通过仅在允许模拟资金的环境执行
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.REFUND, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.REFUND, targetIdField = "id", summary = "审核整单退款")
    public void review(RefundReviewRequest input, String operatorId) {
        if (input == null || !validId(input.getId()) || input.getApproved() == null || !validReason(input.getReviewReason())
                || input.getVersion() == null || input.getVersion() < 0) {
            throw new BusinessException(RefundErrorCode.INVALID_REQUEST);
        }
        String orderId = refundMapper.orderId(input.getId());
        if (orderId == null) {
            throw new BusinessException(RefundErrorCode.NOT_FOUND);
        }
        OrderVO orderVO = orderService.locked(orderId);
        RefundVO refundVO = refundMapper.byOrder(orderId, true);
        if (refundVO == null || !input.getId().equals(refundVO.getId())) {
            throw new BusinessException(RefundErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(input.getVersion(), refundVO.getVersion())) {
            throw new BusinessException(RefundErrorCode.REVIEW_CONFLICT);
        }
        String status = input.getApproved() ? RefundStatusEnum.REFUNDED.getCode() : RefundStatusEnum.REJECTED.getCode();
        String reason = input.getReviewReason().trim();
        if (!RefundStatusEnum.PENDING.getCode().equals(refundVO.getStatus())) {
            if (status.equals(refundVO.getStatus()) && Objects.equals(reason, refundVO.getReviewReason())) {
                return;
            }
            throw new BusinessException(RefundErrorCode.REVIEW_CONFLICT);
        }
        requireRefundable(orderVO);
        if (!Objects.equals(refundVO.getAmount(), orderVO.getPayAmount())) {
            throw new BusinessException(RefundErrorCode.STATE_CONFLICT);
        }
        if (input.getApproved()) {
            if (!mockPaymentPolicy.enabled()) {
                throw new BusinessException(RefundErrorCode.MOCK_DISABLED);
            }
            inventoryService.refund(orderId, operatorId);
        }
        changed(refundMapper.review(refundVO.getId(), input.getVersion(), status, reason, operatorId));
        operation(refundVO.getId(), status, (input.getApproved() ? "模拟整单退款成功：" : "后台拒绝退款：") + reason, operatorId);
        orderService.operation(orderId, input.getApproved() ? "REFUND_SUCCESS" : "REFUND_REJECT", input.getApproved() ? "模拟整单退款成功" : "后台拒绝退款", operatorId);
        notificationEventService.create(orderVO, input.getApproved() ? NotificationTypeEnum.REFUND_APPROVED : NotificationTypeEnum.REFUND_REJECTED,
                "REFUND:" + refundVO.getId() + ":" + input.getVersion() + ":" + status);
        log.info("[售后退款处理]审核退款完成, orderId={}, refundId={}, status={}, operatorId={}", orderId, refundVO.getId(), status, operatorId);
    }

    /**
     * 返回带状态中文说明和操作历史的后台分页
     */
    public RefundPageVO page(RefundQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100
                || (input.getOrderNo() != null && input.getOrderNo().length() > 64)
                || (input.getStatus() != null && !input.getStatus().isEmpty() && Arrays.stream(RefundStatusEnum.values()).noneMatch(status -> status.getCode().equals(input.getStatus())))) {
            throw new BusinessException(RefundErrorCode.INVALID_REQUEST);
        }
        RefundPageVO pageVO = new RefundPageVO();
        pageVO.setRecords(refundMapper.page(input, (long) (input.getPage() - 1) * input.getPageSize()));
        pageVO.getRecords().forEach(this::decorate);
        pageVO.setTotal(refundMapper.count(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 状态选项统一由后端枚举提供
     */
    public List<RefundOptionVO> options() {
        return Arrays.stream(RefundStatusEnum.values()).map(status -> {
            RefundOptionVO optionVO = new RefundOptionVO();
            optionVO.setCode(status.getCode());
            optionVO.setDesc(status.getDesc());
            return optionVO;
        }).toList();
    }

    private RefundVO decorate(RefundVO refundVO) {
        if (refundVO != null) {
            refundVO.setStatusDesc(RefundStatusEnum.valueOf(refundVO.getStatus()).getDesc());
            refundVO.setOperations(refundMapper.operations(refundVO.getId()));
        }
        return refundVO;
    }

    private OrderVO owned(OrderVO orderVO, String memberId) {
        if (memberId == null || !memberId.equals(orderVO.getMemberId())) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        return orderVO;
    }

    private void requireRefundable(OrderVO orderVO) {
        if (!OrderStatusEnum.PENDING_SHIPMENT.getCode().equals(orderVO.getStatus()) || orderVO.getPaidTime() == null
                || orderVO.getPayAmount() == null || orderVO.getPayAmount() < 0) {
            throw new BusinessException(RefundErrorCode.STATE_CONFLICT);
        }
    }

    private boolean validId(String id) {
        return id != null && id.matches("[1-9][0-9]{0,18}");
    }

    private boolean validReason(String reason) {
        return reason != null && !reason.isBlank() && reason.length() <= 256;
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(RefundErrorCode.STATE_CONFLICT);
        }
    }

    private void operation(String id, String action, String description, String operatorId) {
        changed(refundMapper.operation(newId(), id, action, description, operatorId));
    }

    private String newId() {
        return Long.toString(IdGenerator.nextId());
    }
}
