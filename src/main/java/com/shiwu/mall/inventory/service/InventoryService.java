package com.shiwu.mall.inventory.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.inventory.dto.request.InventoryAdjustRequest;
import com.shiwu.mall.inventory.dto.request.InventoryQueryRequest;
import com.shiwu.mall.inventory.dto.vo.InventoryLogPageVO;
import com.shiwu.mall.inventory.dto.vo.InventoryPageVO;
import com.shiwu.mall.inventory.entity.InventoryReservation;
import com.shiwu.mall.inventory.enums.InventoryActionEnum;
import com.shiwu.mall.inventory.exception.InventoryErrorCode;
import com.shiwu.mall.inventory.mapper.InventoryMapper;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.mapper.ProductMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以数据库锁和条件更新维护可用库存与订单预占
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryMapper inventoryMapper;
    private final ProductMapper productMapper;

    /**
     * 按分类树、商品、规格顺序加锁并返回当前读商品快照，须在调用事务中使用
     */
    @Transactional
    public Map<String, ProductVO> lockForOrder(Collection<String> skuIds) {
        List<CategoryVO> categories = productMapper.lockCategories();
        lockProductsAndSkus(skuIds);
        Set<String> visible = new HashSet<>();
        boolean changed;
        do {
            changed = false;
            for (CategoryVO category : categories) {
                if (Integer.valueOf(1).equals(category.getStatus())
                        && ("0".equals(category.getParentId()) || visible.contains(category.getParentId()))) {
                    changed |= visible.add(category.getId());
                }
            }
        } while (changed);
        Map<String, ProductVO> products = new HashMap<>();
        for (String skuId : skuIds) {
            ProductVO productVO = inventoryMapper.snapshot(skuId);
            if (productVO == null || !Integer.valueOf(1).equals(productVO.getSkuStatus()) || !"ON_SALE".equals(productVO.getStatus()) || !visible.contains(productVO.getCategoryId())) {
                throw new BusinessException(OrderErrorCode.PRODUCT_UNAVAILABLE);
            }
            products.put(skuId, productVO);
        }
        return products;
    }

    /**
     * 原子预占订单全部规格，调用者已锁定订单或新建订单并持有商品规格锁
     */
    @Transactional
    public void reserve(String orderId, List<OrderItemVO> items, String operatorId) {
        List<InventoryReservation> existing = inventoryMapper.reservations(orderId);
        if (!existing.isEmpty()) {
            boolean same = existing.size() == items.size() && existing.stream().allMatch(reservation ->
                    "HOLD".equals(reservation.getStatus()) && items.stream().anyMatch(item ->
                            item.getSkuId().equals(reservation.getSkuId()) && item.getQuantity().equals(reservation.getQuantity())));
            if (!same) {
                throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
            }
            return;
        }
        for (OrderItemVO item : items.stream().sorted(Comparator.comparing(item -> Long.valueOf(item.getSkuId()))).toList()) {
            requireChanged(inventoryMapper.reserve(item.getSkuId(), item.getQuantity(), operatorId), InventoryErrorCode.STOCK_INSUFFICIENT);
            inventoryMapper.insertReservation(newId(), orderId, item, operatorId);
            writeLog(item.getSkuId(), orderId, "RESERVE", item.getQuantity(), "下单预占", operatorId);
        }
    }

    /**
     * 支付方先锁订单后调用，确认预占幂等且只记录一次流水
     */
    @Transactional
    public void confirm(String orderId, String operatorId) {
        settle(orderId, operatorId, false);
    }

    /**
     * 取消或关闭方先锁订单后调用，释放预占幂等且只记录一次流水
     */
    @Transactional
    public void release(String orderId, String operatorId) {
        settle(orderId, operatorId, true);
    }

    /**
     * 订单与售后锁后回补已确认库存，终态使用 REFUNDED 并只写一次流水
     */
    @Transactional
    public void refund(String orderId, String operatorId) {
        List<InventoryReservation> snapshot = inventoryMapper.reservationSnapshot(orderId);
        if (snapshot.isEmpty()) {
            throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
        }
        if (snapshot.stream().allMatch(item -> "REFUNDED".equals(item.getStatus()))) {
            return;
        }
        List<String> skuIds = snapshot.stream().map(InventoryReservation::getSkuId).toList();
        lockProductsAndSkus(skuIds);
        List<InventoryReservation> reservations = inventoryMapper.reservations(orderId);
        if (reservations.size() != skuIds.size() || reservations.stream().anyMatch(item -> !skuIds.contains(item.getSkuId())
                || !"CONFIRMED".equals(item.getStatus()) || item.getQuantity() == null || item.getQuantity() <= 0)) {
            throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
        }
        for (InventoryReservation reservation : reservations) {
            requireChanged(inventoryMapper.refundStock(reservation.getSkuId(), reservation.getQuantity(), operatorId), InventoryErrorCode.STOCK_LIMIT);
            requireChanged(inventoryMapper.refundReservation(reservation.getId(), operatorId), InventoryErrorCode.STATE_CONFLICT);
            requireChanged(inventoryMapper.insertLog(newId(), reservation.getSkuId(), orderId, "REFUND", reservation.getQuantity(), "退款回补", operatorId), InventoryErrorCode.STATE_CONFLICT);
        }
    }

    /**
     * 查询库存分页
     */
    public InventoryPageVO page(InventoryQueryRequest input) {
        validatePage(input);
        InventoryPageVO pageVO = new InventoryPageVO();
        pageVO.setRecords(inventoryMapper.page(input, offset(input)));
        pageVO.setTotal(inventoryMapper.count(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 查询库存流水分页
     */
    public InventoryLogPageVO logs(InventoryQueryRequest input) {
        validatePage(input);
        InventoryLogPageVO pageVO = new InventoryLogPageVO();
        pageVO.setRecords(inventoryMapper.logs(input, offset(input)));
        pageVO.getRecords().forEach(item -> item.setActionDesc(InventoryActionEnum.description(item.getAction())));
        pageVO.setTotal(inventoryMapper.logCount(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 带审计调整可用库存，预占数量独立维护并保护释放时整数上界
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.INVENTORY, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.INVENTORY, targetIdField = "skuId", summary = "调整可用库存")
    public void adjust(InventoryAdjustRequest input, String operatorId) {
        if (input == null || input.getSkuId() == null || !input.getSkuId().matches("[1-9][0-9]{0,18}")
                || input.getQuantity() == null || input.getQuantity() == 0 || input.getReason() == null
                || input.getReason().isBlank() || input.getReason().trim().length() > 256) {
            throw new BusinessException(InventoryErrorCode.ADJUST_INVALID);
        }
        lockProductsAndSkus(List.of(input.getSkuId()));
        requireChanged(inventoryMapper.adjust(input.getSkuId(), input.getQuantity(), operatorId), InventoryErrorCode.STOCK_LIMIT);
        writeLog(input.getSkuId(), "0", "ADJUST", input.getQuantity(), input.getReason().trim(), operatorId);
        log.info("[库存处理]可用库存调整完成, skuId={}, quantity={}, operatorId={}", input.getSkuId(), input.getQuantity(), operatorId);
    }

    private void settle(String orderId, String operatorId, boolean release) {
        List<InventoryReservation> snapshot = inventoryMapper.reservationSnapshot(orderId);
        if (snapshot.isEmpty()) {
            // 外层旧快照可能早于订单创建，拒绝并回滚，不能把缺失预占当作结算成功
            throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
        }
        String targetStatus = release ? "RELEASED" : "CONFIRMED";
        if (snapshot.stream().allMatch(item -> targetStatus.equals(item.getStatus()))) {
            // 终态不会再次变化，允许商品删除后的重复钩子调用直接幂等返回
            return;
        }
        List<String> skuIds = snapshot.stream().map(InventoryReservation::getSkuId).toList();
        // 与创建严格保持商品、规格、预占的顺序，避免 MySQL RR 范围间隙锁形成等待环
        lockProductsAndSkus(skuIds);
        List<InventoryReservation> reservations = inventoryMapper.reservations(orderId);
        if (reservations.size() != skuIds.size() || reservations.stream().anyMatch(item -> !skuIds.contains(item.getSkuId()))) {
            throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
        }
        if (reservations.stream().anyMatch(item -> !"HOLD".equals(item.getStatus()) && !targetStatus.equals(item.getStatus()))) {
            throw new BusinessException(InventoryErrorCode.STATE_CONFLICT);
        }
        List<InventoryReservation> held = reservations.stream().filter(item -> "HOLD".equals(item.getStatus())).toList();
        for (InventoryReservation reservation : held) {
            requireChanged(inventoryMapper.settle(reservation.getSkuId(), reservation.getQuantity(), release, operatorId), InventoryErrorCode.STATE_CONFLICT);
            requireChanged(inventoryMapper.reservationStatus(reservation.getId(), targetStatus, operatorId), InventoryErrorCode.STATE_CONFLICT);
            writeLog(reservation.getSkuId(), orderId, release ? "RELEASE" : "CONFIRM", reservation.getQuantity(), release ? "取消释放" : "支付确认", operatorId);
        }
    }

    private void lockProductsAndSkus(Collection<String> skuIds) {
        List<String> sortedSkus = skuIds.stream().distinct().sorted(Comparator.comparing(Long::valueOf)).toList();
        Set<String> productIds = new TreeSet<>(Comparator.comparing(Long::valueOf));
        for (String skuId : sortedSkus) {
            String productId = inventoryMapper.productId(skuId);
            if (productId == null) {
                throw new BusinessException(InventoryErrorCode.SKU_NOT_FOUND);
            }
            productIds.add(productId);
        }
        for (String productId : productIds) {
            if (productMapper.lockProduct(productId) == null) {
                throw new BusinessException(InventoryErrorCode.SKU_NOT_FOUND);
            }
        }
        for (String skuId : sortedSkus) {
            if (inventoryMapper.lockSku(skuId) == null) {
                throw new BusinessException(InventoryErrorCode.SKU_NOT_FOUND);
            }
        }
    }

    private void writeLog(String skuId, String orderId, String action, int quantity, String reason, String operatorId) {
        inventoryMapper.insertLog(newId(), skuId, orderId, action, quantity, reason, operatorId);
    }

    private void requireChanged(int count, InventoryErrorCode errorCode) {
        if (count != 1) {
            throw new BusinessException(errorCode);
        }
    }

    private void validatePage(InventoryQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100) {
            throw new BusinessException(InventoryErrorCode.ADJUST_INVALID);
        }
    }

    private long offset(InventoryQueryRequest input) {
        return (long) (input.getPage() - 1) * input.getPageSize();
    }

    private String newId() {
        return Long.toString(IdGenerator.nextId());
    }
}
