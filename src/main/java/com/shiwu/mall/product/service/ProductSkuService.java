package com.shiwu.mall.product.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.product.dto.request.ProductSaveRequest;
import com.shiwu.mall.product.dto.request.ProductSkuRequest;
import com.shiwu.mall.product.dto.request.ProductSpecificationRequest;
import com.shiwu.mall.product.dto.vo.ProductSkuVO;
import com.shiwu.mall.product.dto.vo.ProductSpecificationVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.mapper.ProductSkuMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 校验规格定义并维护组合身份、独立库存及历史规格
 */
@Service
@RequiredArgsConstructor
public class ProductSkuService {

    private final ProductSkuMapper productSkuMapper;
    private final ObjectMapper objectMapper;

    /**
     * 归一化规格定义和组合，兼容未提供数组的单规格请求
     */
    public List<ProductSkuVO> normalize(ProductSaveRequest input) {
        List<ProductSpecificationRequest> definitions = input.getSpecifications();
        if (definitions == null) {
            definitions = List.of();
        }
        if (definitions.size() > 3) {
            invalid();
        }
        Set<String> names = new HashSet<>();
        int combinations = 1;
        for (ProductSpecificationRequest definition : definitions) {
            if (definition == null) {
                invalid();
            }
            definition.setName(normalized(definition.getName(), 16));
            if (!names.add(definition.getName()) || definition.getValues() == null
                    || definition.getValues().isEmpty() || definition.getValues().size() > 10) {
                invalid();
            }
            List<String> values = definition.getValues().stream().map(value -> normalized(value, 32)).toList();
            if (new HashSet<>(values).size() != values.size()) {
                invalid();
            }
            definition.setValues(values);
            combinations *= values.size();
        }
        if (combinations > 100) {
            invalid();
        }
        input.setSpecifications(definitions);
        input.setSpecificationsJson(objectMapper.writeValueAsString(definitions));
        List<ProductSkuRequest> requests = input.getSkus();
        if (requests == null) {
            if (!definitions.isEmpty()) {
                invalid();
            }
            ProductSkuRequest defaultSku = new ProductSkuRequest();
            defaultSku.setSpecValues(List.of());
            defaultSku.setPrice(input.getPrice());
            defaultSku.setStock(input.getStock());
            requests = List.of(defaultSku);
        }
        if (requests.isEmpty() || requests.size() > 100) {
            invalid();
        }
        Set<String> keys = new HashSet<>();
        Set<String> ids = new HashSet<>();
        List<ProductSkuVO> skus = new ArrayList<>();
        for (ProductSkuRequest request : requests) {
            if (request == null || request.getSpecValues() == null || request.getSpecValues().size() != definitions.size()
                    || request.getPrice() == null || request.getPrice() < 1 || request.getPrice() > 1000000000
                    || request.getStock() == null || request.getStock() < 0 || request.getStock() > 1000000000
                    || request.getStatus() == null || (request.getStatus() != 0 && request.getStatus() != 1)) {
                invalid();
            }
            List<String> values = request.getSpecValues().stream().map(value -> normalized(value, 32)).toList();
            StringBuilder key = new StringBuilder();
            for (int index = 0; index < definitions.size(); index++) {
                ProductSpecificationRequest definition = definitions.get(index);
                if (!definition.getValues().contains(values.get(index))) {
                    invalid();
                }
                appendKey(key, definition.getName());
                appendKey(key, values.get(index));
            }
            if (key.length() > 256 || !keys.add(key.toString())) {
                invalid();
            }
            if (request.getId() != null && !request.getId().isBlank()
                    && (!request.getId().matches("[1-9][0-9]{0,18}") || !ids.add(request.getId()))) {
                throw new BusinessException(ProductErrorCode.SKU_ID_INVALID);
            }
            ProductSkuVO skuVO = new ProductSkuVO();
            skuVO.setId(request.getId() == null || request.getId().isBlank() ? null : request.getId());
            skuVO.setName(values.isEmpty() ? "默认规格" : String.join(" / ", values));
            skuVO.setSpecKey(key.toString());
            skuVO.setSpecValues(values);
            skuVO.setSpecValuesJson(objectMapper.writeValueAsString(values));
            skuVO.setPrice(request.getPrice());
            skuVO.setStock(request.getStock());
            skuVO.setStatus(request.getStatus());
            skus.add(skuVO);
        }
        if (skus.stream().noneMatch(sku -> Integer.valueOf(1).equals(sku.getStatus()))) {
            invalid();
        }
        return skus;
    }

    /**
     * 旧客户端仅允许继续编辑原单规格，防止无意停用全部组合
     */
    public void requireLegacyDefault(String productId) {
        List<ProductSkuVO> existing = productSkuMapper.list(productId, true);
        if (existing.size() != 1 || !"".equals(existing.get(0).getSpecKey())) {
            throw new BusinessException(ProductErrorCode.SPECIFICATION_INVALID);
        }
    }

    /**
     * 商品写锁内保存规格，组合身份不可修改，缺失行仅停用
     */
    public void save(String productId, List<ProductSkuVO> requested, String operatorId) {
        List<ProductSkuVO> existing = productSkuMapper.list(productId, true);
        Set<String> retainedIds = new HashSet<>();
        try {
            for (ProductSkuVO skuVO : requested) {
                ProductSkuVO current;
                if (skuVO.getId() != null) {
                    current = existing.stream().filter(sku -> sku.getId().equals(skuVO.getId())).findFirst()
                            .orElseThrow(() -> new BusinessException(ProductErrorCode.SKU_ID_INVALID));
                    if (!current.getSpecKey().equals(skuVO.getSpecKey())) {
                        throw new BusinessException(ProductErrorCode.SKU_ID_INVALID);
                    }
                } else {
                    current = existing.stream().filter(sku -> sku.getSpecKey().equals(skuVO.getSpecKey())).findFirst().orElse(null);
                }
                if (current == null) {
                    skuVO.setId(Long.toString(IdGenerator.nextId()));
                    productSkuMapper.insert(productId, skuVO, operatorId);
                } else {
                    skuVO.setId(current.getId());
                    update(productId, skuVO, current, operatorId);
                }
                retainedIds.add(skuVO.getId());
            }
            for (ProductSkuVO current : existing) {
                if (!retainedIds.contains(current.getId()) && Integer.valueOf(1).equals(current.getStatus())) {
                    ProductSkuVO disabled = new ProductSkuVO();
                    disabled.setId(current.getId());
                    disabled.setPrice(current.getPrice());
                    disabled.setStock(current.getStock());
                    disabled.setStatus(0);
                    update(productId, disabled, current, operatorId);
                }
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ProductErrorCode.SKU_COMBINATION_EXISTS);
        }
    }

    /**
     * 组装详情规格，保留管理员所需的停用历史行
     */
    public void decorate(ProductVO productVO, boolean publicOnly) {
        String json = productVO.getSpecificationsJson();
        productVO.setSpecifications(json == null || json.isBlank() ? List.of()
                : objectMapper.readValue(json, new TypeReference<List<ProductSpecificationVO>>() { }));
        List<ProductSkuVO> skus = productSkuMapper.list(productVO.getId(), false);
        for (ProductSkuVO skuVO : skus) {
            String values = skuVO.getSpecValuesJson();
            skuVO.setSpecValues(values == null || values.isBlank() ? List.of()
                    : objectMapper.readValue(values, new TypeReference<List<String>>() { }));
            skuVO.setStatusDesc(Integer.valueOf(1).equals(skuVO.getStatus()) ? "启用" : "停用");
            StringBuilder currentKey = new StringBuilder();
            boolean currentDefinition = skuVO.getSpecValues().size() == productVO.getSpecifications().size();
            if (currentDefinition) {
                for (int index = 0; index < productVO.getSpecifications().size(); index++) {
                    ProductSpecificationVO definition = productVO.getSpecifications().get(index);
                    String value = skuVO.getSpecValues().get(index);
                    currentDefinition &= definition.getValues().contains(value);
                    appendKey(currentKey, definition.getName());
                    appendKey(currentKey, value);
                }
            }
            skuVO.setCurrentDefinition(currentDefinition && currentKey.toString().equals(skuVO.getSpecKey()));
        }
        productVO.setSkus(skus.stream().filter(sku -> !publicOnly || (Integer.valueOf(1).equals(sku.getStatus())
                && Boolean.TRUE.equals(sku.getCurrentDefinition()))).toList());
    }

    private void update(String productId, ProductSkuVO skuVO, ProductSkuVO current, String operatorId) {
        if (Integer.valueOf(0).equals(skuVO.getStatus()) && current.getReservedStock() > 0) {
            throw new BusinessException(ProductErrorCode.SKU_HELD);
        }
        if ((long) skuVO.getStock() + current.getReservedStock() > Integer.MAX_VALUE
                || productSkuMapper.update(productId, skuVO, operatorId) != 1) {
            throw new BusinessException(ProductErrorCode.STOCK_LIMIT);
        }
    }

    private String normalized(String value, int maximum) {
        if (value == null || value.trim().isEmpty() || value.trim().length() > maximum) {
            invalid();
        }
        return value.trim();
    }

    private void appendKey(StringBuilder key, String value) {
        key.append(value.length()).append(':').append(value);
    }

    private void invalid() {
        throw new BusinessException(ProductErrorCode.SPECIFICATION_INVALID);
    }
}
