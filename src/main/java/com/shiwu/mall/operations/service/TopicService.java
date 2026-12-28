package com.shiwu.mall.operations.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.operations.dto.request.TopicDeleteRequest;
import com.shiwu.mall.operations.dto.request.TopicSaveRequest;
import com.shiwu.mall.operations.dto.vo.TopicDetailVO;
import com.shiwu.mall.operations.dto.vo.TopicOptionsVO;
import com.shiwu.mall.operations.dto.vo.TopicProductVO;
import com.shiwu.mall.operations.dto.vo.TopicStatusVO;
import com.shiwu.mall.operations.dto.vo.TopicSummaryVO;
import com.shiwu.mall.operations.dto.vo.TopicVO;
import com.shiwu.mall.operations.enums.TopicStatusEnum;
import com.shiwu.mall.operations.exception.TopicErrorCode;
import com.shiwu.mall.operations.mapper.TopicMapper;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.mapper.ProductMapper;
import com.shiwu.mall.product.service.ProductImageService;
import com.shiwu.mall.product.service.ProductService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以共享父锁、版本和UTC有效期管理首页专题
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TopicService {

    private final TopicMapper topicMapper;
    private final ProductMapper productMapper;
    private final ProductService productService;
    private final ProductImageService productImageService;
    @Qualifier("topicClock")
    private final Clock topicClock;

    /**
     * 返回专题状态选项
     */
    @PreAuthorize("hasAnyAuthority('operations:topic:read','operations:topic:write')")
    public TopicOptionsVO options() {
        TopicOptionsVO optionsVO = new TopicOptionsVO();
        optionsVO.setStatuses(Arrays.stream(TopicStatusEnum.values()).map(status -> {
            TopicStatusVO statusVO = new TopicStatusVO();
            statusVO.setCode(status.getCode());
            statusVO.setDesc(status.getDesc());
            statusVO.setValue(status.getValue());
            return statusVO;
        }).toList());
        return optionsVO;
    }

    /**
     * 查询后台最多一百条专题与关联ID
     */
    @PreAuthorize("hasAuthority('operations:topic:read')")
    public List<TopicVO> list(String keyword, Integer status) {
        if (status != null && !Objects.equals(status, 0) && !Objects.equals(status, 1)) {
            invalid();
        }
        List<TopicVO> topicVOs = topicMapper.list(pattern(keyword), status);
        topicVOs.forEach(this::decorate);
        return topicVOs;
    }

    /**
     * 后台编辑保留已删除关联项，供管理员主动移除
     */
    @PreAuthorize("hasAuthority('operations:topic:read')")
    public TopicVO detail(String id) {
        requireId(id);
        TopicVO topicVO = topicMapper.detail(id);
        if (topicVO == null) {
            throw new BusinessException(TopicErrorCode.TOPIC_NOT_FOUND);
        }
        decorate(topicVO);
        topicVO.setProducts(topicMapper.products(id));
        return topicVO;
    }

    /**
     * 使用独立专题权限投影当前可售商品
     */
    @PreAuthorize("hasAnyAuthority('operations:topic:read','operations:topic:write')")
    public List<TopicProductVO> productOptions(String keyword) {
        String searchPattern = pattern(keyword);
        List<String> categoryIds = productService.categories(true).stream().map(CategoryVO::getId).toList();
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return topicMapper.productOptions(searchPattern, categoryIds).stream()
                .filter(option -> currentProduct(option.getId()) != null).toList();
    }

    /**
     * 先锁已有专题父行，再校验并同事务替换全部商品关联
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @PreAuthorize("hasAuthority('operations:topic:write')")
    @AuditOperation(module = AdminModuleEnum.OPERATIONS, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.OPERATIONS_TOPIC, targetIdField = "id", summary = "保存首页专题", resolveSaveAction = true)
    public String save(TopicSaveRequest input, String operatorId) {
        validate(input);
        lockTopics();
        String id = input.getId();
        boolean create = id == null || id.isBlank();
        if (!create) {
            locked(id, input.getVersion());
        } else if (topicMapper.count() >= 100) {
            throw new BusinessException(TopicErrorCode.TOPIC_LIMIT);
        }
        if (productMapper.countImages(List.of(input.getImageId())) != 1) {
            throw new BusinessException(TopicErrorCode.IMAGE_NOT_FOUND);
        }
        if (topicMapper.productCount(input.getProductIds()) != input.getProductIds().size()) {
            throw new BusinessException(TopicErrorCode.PRODUCT_NOT_FOUND);
        }
        if (create) {
            id = Long.toString(IdGenerator.nextId());
            topicMapper.insert(id, input, operatorId);
        } else {
            changed(topicMapper.update(input, operatorId));
        }
        topicMapper.deleteProducts(id);
        for (int index = 0; index < input.getProductIds().size(); index++) {
            topicMapper.insertProduct(Long.toString(IdGenerator.nextId()), id, input.getProductIds().get(index), index, operatorId);
        }
        log.info("[首页专题处理]保存专题完成, topicId={}, operatorId={}", id, operatorId);
        return id;
    }

    /**
     * 共享总量锁与版本条件保护删除
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @PreAuthorize("hasAuthority('operations:topic:write')")
    @AuditOperation(module = AdminModuleEnum.OPERATIONS, action = AdminAuditActionEnum.DELETE,
            targetType = AdminAuditTargetEnum.OPERATIONS_TOPIC, targetIdField = "id", summary = "删除首页专题")
    public void delete(TopicDeleteRequest input, String operatorId) {
        if (input == null) {
            invalid();
        }
        lockTopics();
        locked(input.getId(), input.getVersion());
        changed(topicMapper.delete(input.getId(), input.getVersion()));
        topicMapper.deleteProducts(input.getId());
        log.info("[首页专题处理]删除专题完成, topicId={}, operatorId={}", input.getId(), operatorId);
    }

    /**
     * 首页公开前六个当前生效专题
     */
    public List<TopicSummaryVO> publicList() {
        return topicMapper.publicList(now()).stream().map(this::summary).toList();
    }

    /**
     * 逐件复用商品公开详情校验完整分类链，并过滤停用或旧规格SKU
     */
    public TopicDetailVO publicDetail(String id) {
        TopicVO topicVO = requireActive(id);
        TopicDetailVO detailVO = new TopicDetailVO();
        copySummary(topicVO, detailVO);
        List<ProductVO> productVOs = new ArrayList<>();
        for (TopicProductVO option : topicMapper.products(id)) {
            ProductVO productVO = currentProduct(option.getId());
            if (productVO != null) {
                productVOs.add(productVO);
            }
        }
        requireActive(id);
        detailVO.setProducts(productVOs);
        return detailVO;
    }

    /**
     * 仅按当前有效专题ID开放封面，不暴露孤立图片
     */
    public ProductImage publicImage(String id) {
        TopicVO topicVO = requireActive(id);
        ProductImage image = productImageService.image(topicVO.getImageId());
        requireActive(id);
        return image;
    }

    private ProductVO currentProduct(String id) {
        try {
            ProductVO productVO = productService.detail(id, true);
            return productVO.getSkus().isEmpty() ? null : productVO;
        } catch (BusinessException exception) {
            if (exception.getErrorCode() != ProductErrorCode.PRODUCT_NOT_FOUND) {
                throw exception;
            }
            return null;
        }
    }

    private TopicVO requireActive(String id) {
        requireId(id);
        TopicVO topicVO = topicMapper.publicDetail(id, now());
        if (topicVO == null) {
            throw new BusinessException(TopicErrorCode.TOPIC_NOT_FOUND);
        }
        return topicVO;
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(topicClock.instant(), ZoneOffset.UTC);
    }

    private void decorate(TopicVO topicVO) {
        topicVO.setImageUrl("/api/admin/operations/topic/image/" + topicVO.getImageId());
        topicVO.setStatusDesc(Arrays.stream(TopicStatusEnum.values())
                .filter(status -> Objects.equals(status.getValue(), topicVO.getStatus()))
                .map(TopicStatusEnum::getDesc).findFirst().orElse("未知"));
        topicVO.setProductIds(topicMapper.products(topicVO.getId()).stream().map(TopicProductVO::getId).toList());
    }

    private TopicSummaryVO summary(TopicVO topicVO) {
        TopicSummaryVO summaryVO = new TopicSummaryVO();
        copySummary(topicVO, summaryVO);
        return summaryVO;
    }

    private void copySummary(TopicVO topicVO, TopicSummaryVO summaryVO) {
        summaryVO.setId(topicVO.getId());
        summaryVO.setTitle(topicVO.getTitle());
        summaryVO.setDescription(topicVO.getDescription());
        summaryVO.setImageUrl("/api/h5/operations/topic/image/" + topicVO.getId());
    }

    private void validate(TopicSaveRequest input) {
        if (input == null || input.getTitle() == null || input.getTitle().isBlank()
                || input.getTitle().trim().codePointCount(0, input.getTitle().trim().length()) > 64
                || input.getDescription() == null || input.getDescription().isBlank()
                || input.getDescription().codePointCount(0, input.getDescription().length()) > 512
                || (!Objects.equals(input.getStatus(), 0) && !Objects.equals(input.getStatus(), 1))
                || input.getSortOrder() == null || input.getStartsAt() == null || input.getEndsAt() == null
                || !input.getStartsAt().isBefore(input.getEndsAt())
                || input.getProductIds() == null || input.getProductIds().isEmpty() || input.getProductIds().size() > 50
                || new HashSet<>(input.getProductIds()).size() != input.getProductIds().size()) {
            invalid();
        }
        input.setTitle(input.getTitle().trim());
        input.setDescription(input.getDescription().trim());
        requireId(input.getImageId());
        input.getProductIds().forEach(this::requireId);
    }

    private String pattern(String keyword) {
        String value = keyword == null ? "" : keyword.trim();
        if (value.codePointCount(0, value.length()) > 64) {
            invalid();
        }
        return value.isEmpty() ? "" : "%" + value.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private void requireId(String id) {
        try {
            if (id == null || !id.matches("[1-9][0-9]{0,18}") || Long.parseLong(id) <= 0) {
                invalid();
            }
        } catch (NumberFormatException exception) {
            invalid();
        }
    }

    private void lockTopics() {
        if (topicMapper.lockTopics() == null) {
            throw new IllegalStateException("专题模块锁行尚未初始化");
        }
    }

    private void locked(String id, Integer version) {
        requireId(id);
        if (version == null || version < 0) {
            invalid();
        }
        TopicVO topicVO = topicMapper.locked(id);
        if (topicVO == null) {
            throw new BusinessException(TopicErrorCode.TOPIC_NOT_FOUND);
        }
        if (!Objects.equals(topicVO.getVersion(), version) || version == Integer.MAX_VALUE) {
            throw new BusinessException(TopicErrorCode.VERSION_CONFLICT);
        }
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(TopicErrorCode.VERSION_CONFLICT);
        }
    }

    private void invalid() {
        throw new BusinessException(TopicErrorCode.INVALID_REQUEST);
    }
}
