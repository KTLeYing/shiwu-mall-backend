package com.shiwu.mall.inventory.service;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.inventory.dto.request.InventoryWarningRequest;
import com.shiwu.mall.inventory.exception.InventoryErrorCode;
import com.shiwu.mall.inventory.mapper.InventoryMapper;
import com.shiwu.mall.inventory.mapper.InventoryWarningMapper;
import com.shiwu.mall.product.mapper.ProductMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

/**
 * 使用共享数据库锁维护库存预警配置
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class InventoryWarningService {

    private final InventoryMapper inventoryMapper;
    private final ProductMapper productMapper;
    private final InventoryWarningMapper inventoryWarningMapper;

    /**
     * 先锁商品和规格，再校验版本并保存预警配置
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @AuditOperation(module = AdminModuleEnum.INVENTORY, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.INVENTORY, targetIdField = "skuId", summary = "配置库存预警")
    public void save(InventoryWarningRequest input, String operatorId) {
        String productId = inventoryMapper.productId(input.getSkuId());
        if (productId == null || productMapper.lockProduct(productId) == null || inventoryMapper.lockSku(input.getSkuId()) == null) {
            throw new BusinessException(InventoryErrorCode.SKU_NOT_FOUND);
        }
        Integer version = inventoryWarningMapper.version(input.getSkuId());
        if ((version == null ? 0 : version) != input.getVersion()) {
            throw new BusinessException(InventoryErrorCode.WARNING_VERSION_CONFLICT);
        }
        if (version == null) {
            inventoryWarningMapper.insert(Long.toString(IdGenerator.nextId()), input, operatorId);
        } else if (inventoryWarningMapper.update(input, operatorId) != 1) {
            throw new BusinessException(InventoryErrorCode.WARNING_VERSION_CONFLICT);
        }
        log.info("[库存预警处理]配置保存完成, skuId={}, enabled={}, operatorId={}", input.getSkuId(), input.getEnabled(), operatorId);
    }
}
