package com.shiwu.mall.product.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.product.dto.request.BannerSaveRequest;
import com.shiwu.mall.product.dto.request.CategorySaveRequest;
import com.shiwu.mall.product.dto.request.ProductQueryRequest;
import com.shiwu.mall.product.dto.request.ProductSaveRequest;
import com.shiwu.mall.product.dto.request.ProductStatusRequest;
import com.shiwu.mall.product.dto.request.ResourceDeleteRequest;
import com.shiwu.mall.product.dto.vo.BannerVO;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.dto.vo.ImageVO;
import com.shiwu.mall.product.dto.vo.ProductOptionVO;
import com.shiwu.mall.product.dto.vo.ProductPageVO;
import com.shiwu.mall.product.dto.vo.ProductSkuVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.enums.ProductStatusEnum;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.mapper.ProductMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 管理商品分类、多规格商品、图片顺序和首页轮播配置
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;
    private final ProductSkuService productSkuService;

    /**
     * 查询后台全部分类或 H5 可见分类
     */
    public List<CategoryVO> categories(boolean publicOnly) {
        List<CategoryVO> categories = productMapper.categories();
        if (!publicOnly) {
            return categories;
        }
        Set<String> visibleIds = visibleCategoryIds(categories);
        return categories.stream().filter(category -> visibleIds.contains(category.getId())).toList();
    }

    /**
     * 保存分类，检测同级重名、循环和版本冲突
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.PRODUCT_CATEGORY, targetIdField = "id", summary = "保存商品分类", resolveSaveAction = true)
    public String saveCategory(CategorySaveRequest input, String operatorId) {
        List<CategoryVO> categories = productMapper.lockCategories();
        input.setName(input.getName().trim());
        String currentId = input.getId();
        String parentId = input.getParentId();
        Set<String> visited = new HashSet<>();
        while (!"0".equals(parentId)) {
            if (parentId.equals(currentId) || !visited.add(parentId)) {
                throw new BusinessException(ProductErrorCode.CATEGORY_CYCLE);
            }
            String nextId = parentId;
            CategoryVO parent = categories.stream().filter(category -> category.getId().equals(nextId))
                    .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.CATEGORY_NOT_FOUND));
            parentId = parent.getParentId();
        }
        try {
            if (!StringUtils.hasText(currentId)) {
                currentId = newId();
                productMapper.insertCategory(currentId, input, operatorId);
            } else {
                if (categories.stream().noneMatch(category -> category.getId().equals(input.getId()))) {
                    throw new BusinessException(ProductErrorCode.CATEGORY_NOT_FOUND);
                }
                changed(productMapper.updateCategory(input, operatorId));
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ProductErrorCode.CATEGORY_NAME_EXISTS);
        }
        log.info("[商品分类处理]分类保存完成, categoryId={}, operatorId={}", currentId, operatorId);
        return currentId;
    }

    /**
     * 删除没有商品和子分类的分类
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.DELETE,
            targetType = AdminAuditTargetEnum.PRODUCT_CATEGORY, targetIdField = "id", summary = "删除商品分类")
    public void deleteCategory(ResourceDeleteRequest input, String operatorId) {
        productMapper.lockCategories();
        if (productMapper.lockCategory(input.getId()) == null) {
            throw new BusinessException(ProductErrorCode.CATEGORY_NOT_FOUND);
        }
        if (productMapper.categoryUsage(input.getId()) > 0) {
            throw new BusinessException(ProductErrorCode.CATEGORY_IN_USE);
        }
        changed(productMapper.deleteCategory(input));
        log.info("[商品分类处理]分类删除完成, categoryId={}, operatorId={}", input.getId(), operatorId);
    }

    /**
     * 查询商品分页，H5 仅能看到上架且分类链启用的商品
     */
    public ProductPageVO page(ProductQueryRequest input, boolean publicOnly) {
        if (input.getMinPrice() != null && input.getMaxPrice() != null && input.getMinPrice() > input.getMaxPrice()) {
            throw new BusinessException(ProductErrorCode.PRICE_RANGE_INVALID);
        }
        input.setKeyword(input.getKeyword() == null ? "" : input.getKeyword().trim());
        List<CategoryVO> categories = productMapper.categories();
        List<String> categoryIds = null;
        if (publicOnly) {
            categoryIds = new ArrayList<>(visibleCategoryIds(categories));
        }
        if (StringUtils.hasText(input.getCategoryId())) {
            Set<String> descendants = descendants(input.getCategoryId(), categories);
            if (categoryIds == null) {
                categoryIds = new ArrayList<>(descendants);
            } else {
                categoryIds.removeIf(id -> !descendants.contains(id));
            }
        }
        ProductPageVO pageVO = new ProductPageVO();
        pageVO.setRecords(productMapper.page(input, categoryIds, publicOnly, (long) (input.getPage() - 1) * input.getPageSize()));
        pageVO.getRecords().forEach(product -> decorate(product, publicOnly));
        pageVO.setTotal(productMapper.count(input, categoryIds, publicOnly));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 查询商品详情并组装有序图片
     */
    public ProductVO detail(String id, boolean publicOnly) {
        ProductVO productVO = productMapper.detail(id);
        if (productVO == null || (publicOnly && (!"ON_SALE".equals(productVO.getStatus())
                || !visibleCategoryIds(productMapper.categories()).contains(productVO.getCategoryId())))) {
            throw new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND);
        }
        decorate(productVO, publicOnly);
        productSkuService.decorate(productVO, publicOnly);
        List<ImageVO> images = productMapper.gallery(id);
        images.forEach(image -> image.setUrl(imageUrl(image.getId(), publicOnly)));
        productVO.setImages(images);
        return productVO;
    }

    /**
     * 在同一事务保存商品、独立规格和至多十张有序图片
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.PRODUCT, targetIdField = "id", summary = "保存商品", resolveSaveAction = true)
    public String save(ProductSaveRequest input, String operatorId) {
        validateImages(input.getImageIds());
        boolean legacySave = input.getSpecifications() == null && input.getSkus() == null;
        List<ProductSkuVO> skus = productSkuService.normalize(input);
        CategoryVO category = productMapper.lockCategory(input.getCategoryId());
        if (category == null) {
            throw new BusinessException(ProductErrorCode.CATEGORY_NOT_FOUND);
        }
        if ("ON_SALE".equals(input.getStatus()) && !visibleCategoryIds(productMapper.categories()).contains(category.getId())) {
            throw new BusinessException(ProductErrorCode.CATEGORY_DISABLED);
        }
        input.setName(input.getName().trim());
        input.setSubtitle(input.getSubtitle() == null ? "" : input.getSubtitle().trim());
        input.setDescription(input.getDescription().trim());
        String productId = input.getId();
        if (!StringUtils.hasText(productId)) {
            productId = newId();
            productMapper.insertProduct(productId, input, operatorId);
        } else {
            requireProduct(productId);
            if (legacySave) {
                productSkuService.requireLegacyDefault(productId);
            }
            changed(productMapper.updateProduct(input, operatorId));
        }
        productSkuService.save(productId, skus, operatorId);
        productMapper.deleteGallery(productId);
        for (int index = 0; index < input.getImageIds().size(); index++) {
            productMapper.insertGallery(IdGenerator.nextId(), productId, input.getImageIds().get(index), index, operatorId);
        }
        log.info("[商品处理]商品保存完成, productId={}, status={}, imageCount={}, operatorId={}", productId,
                input.getStatus(), input.getImageIds().size(), operatorId);
        return productId;
    }

    /**
     * 读取指定启用规格的实际售价和库存，供购物车和非锁定试算使用
     */
    public ProductVO sku(String productId, String skuId) {
        ProductVO productVO = detail(productId, true);
        ProductSkuVO skuVO = productVO.getSkus().stream().filter(sku -> sku.getId().equals(skuId)).findFirst()
                .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
        productVO.setSkuId(skuVO.getId());
        productVO.setSkuName(skuVO.getName());
        productVO.setSkuStatus(skuVO.getStatus());
        productVO.setPrice(skuVO.getPrice());
        productVO.setStock(skuVO.getStock());
        return productVO;
    }

    /**
     * 修改商品上下架状态并检测并发编辑
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.PRODUCT, targetIdField = "id", summary = "修改商品上下架状态")
    public void changeStatus(ProductStatusRequest input, String operatorId) {
        requireProduct(input.getId());
        ProductVO productVO = detail(input.getId(), false);
        if ("ON_SALE".equals(input.getStatus())) {
            if (!visibleCategoryIds(productMapper.categories()).contains(productVO.getCategoryId())) {
                throw new BusinessException(ProductErrorCode.CATEGORY_DISABLED);
            }
            validateImages(productVO.getImages().stream().map(ImageVO::getId).toList());
        }
        changed(productMapper.changeStatus(input, operatorId));
        log.info("[商品处理]商品状态变更, productId={}, status={}, operatorId={}", input.getId(), input.getStatus(), operatorId);
    }

    /**
     * 仅删除已下架且没有轮播或待售后订单引用的商品，商品锁协调支付与退款
     * 使用读已提交保证检查不受此前快照影响，查询订单时不加锁以保持订单先于商品的锁序
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.DELETE,
            targetType = AdminAuditTargetEnum.PRODUCT, targetIdField = "id", summary = "删除商品")
    public void delete(ResourceDeleteRequest input, String operatorId) {
        requireProduct(input.getId());
        if (!"OFF_SALE".equals(detail(input.getId(), false).getStatus())) {
            throw new BusinessException(ProductErrorCode.PRODUCT_ON_SALE);
        }
        if (productMapper.bannerUsage(input.getId()) > 0) {
            throw new BusinessException(ProductErrorCode.PRODUCT_IN_USE);
        }
        if (productMapper.reservedStock(input.getId()) > 0) {
            throw new BusinessException(ProductErrorCode.INVENTORY_HELD);
        }
        if (productMapper.refundableReservations(input.getId()) > 0) {
            throw new BusinessException(ProductErrorCode.REFUNDABLE_ORDER_EXISTS);
        }
        changed(productMapper.deleteProduct(input));
        productMapper.deleteSku(input.getId());
        productMapper.deleteGallery(input.getId());
        log.info("[商品处理]商品删除完成, productId={}, operatorId={}", input.getId(), operatorId);
    }

    /**
     * 查询全部轮播或前台有效轮播
     */
    public List<BannerVO> banners(boolean publicOnly) {
        return productMapper.banners().stream().filter(banner -> !publicOnly || Integer.valueOf(1).equals(banner.getStatus()))
                .filter(banner -> !publicOnly || !hasLinkedProduct(banner.getProductId()) || publicProductExists(banner.getProductId()))
                .peek(banner -> banner.setImageUrl(imageUrl(banner.getImageId(), publicOnly))).toList();
    }

    /**
     * 保存轮播图并检查图片及目标商品
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.PRODUCT_BANNER, targetIdField = "id", summary = "保存首页轮播图", resolveSaveAction = true)
    public String saveBanner(BannerSaveRequest input, String operatorId) {
        if (productMapper.countImages(List.of(input.getImageId())) != 1) {
            throw new BusinessException(ProductErrorCode.IMAGE_NOT_FOUND);
        }
        if (hasLinkedProduct(input.getProductId())) {
            requireProduct(input.getProductId());
            if (Integer.valueOf(1).equals(input.getStatus())) {
                detail(input.getProductId(), true);
            }
        } else {
            input.setProductId("0");
        }
        input.setTitle(input.getTitle().trim());
        String bannerId = input.getId();
        if (!StringUtils.hasText(bannerId)) {
            bannerId = newId();
            productMapper.insertBanner(bannerId, input, operatorId);
        } else {
            changed(productMapper.updateBanner(input, operatorId));
        }
        log.info("[首页运营处理]轮播图保存完成, bannerId={}, operatorId={}", bannerId, operatorId);
        return bannerId;
    }

    /**
     * 删除指定版本的轮播图
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.PRODUCT, action = AdminAuditActionEnum.DELETE,
            targetType = AdminAuditTargetEnum.PRODUCT_BANNER, targetIdField = "id", summary = "删除首页轮播图")
    public void deleteBanner(ResourceDeleteRequest input, String operatorId) {
        changed(productMapper.deleteBanner(input));
        log.info("[首页运营处理]轮播图删除完成, bannerId={}, operatorId={}", input.getId(), operatorId);
    }

    /**
     * 检查图片是否允许公开读取，未发布商品的图片不公开
     */
    public void requirePublicImage(String imageId) {
        if (productMapper.publicImageUsage(imageId, new ArrayList<>(visibleCategoryIds(productMapper.categories()))) < 1) {
            throw new BusinessException(ProductErrorCode.IMAGE_NOT_FOUND);
        }
    }

    /**
     * 返回后端维护的商品状态下拉项
     */
    public List<ProductOptionVO> options() {
        return Arrays.stream(ProductStatusEnum.values()).map(status -> {
            ProductOptionVO optionVO = new ProductOptionVO();
            optionVO.setCode(status.getCode());
            optionVO.setDesc(status.getDesc());
            return optionVO;
        }).toList();
    }

    /**
     * 校验图片数量、去重和存在性，服务层也执行防止绕过请求校验
     */
    private void validateImages(List<String> imageIds) {
        if (imageIds == null || imageIds.isEmpty() || imageIds.size() > 10 || new HashSet<>(imageIds).size() != imageIds.size()) {
            throw new BusinessException(ProductErrorCode.IMAGE_COUNT_INVALID);
        }
        if (productMapper.countImages(imageIds) != imageIds.size()) {
            throw new BusinessException(ProductErrorCode.IMAGE_NOT_FOUND);
        }
    }

    /**
     * 根据完整启用链计算可见分类，自动排除历史循环和孤立分类
     */
    private Set<String> visibleCategoryIds(List<CategoryVO> categories) {
        Set<String> visibleIds = new LinkedHashSet<>();
        boolean changed;
        do {
            changed = false;
            for (CategoryVO category : categories) {
                if (Integer.valueOf(1).equals(category.getStatus())
                        && ("0".equals(category.getParentId()) || visibleIds.contains(category.getParentId()))) {
                    changed |= visibleIds.add(category.getId());
                }
            }
        } while (changed);
        return visibleIds;
    }

    /**
     * 查询所选分类及其全部后代，避免循环导致无限遍历
     */
    private Set<String> descendants(String categoryId, List<CategoryVO> categories) {
        Set<String> ids = new HashSet<>();
        ids.add(categoryId);
        boolean changed;
        do {
            changed = false;
            for (CategoryVO category : categories) {
                if (ids.contains(category.getParentId())) {
                    changed |= ids.add(category.getId());
                }
            }
        } while (changed);
        return ids;
    }

    /**
     * 填充状态名称和当前端图片地址
     */
    private void decorate(ProductVO productVO, boolean publicOnly) {
        productVO.setCoverUrl(productVO.getCoverId() == null ? "" : imageUrl(productVO.getCoverId(), publicOnly));
        productVO.setStatusDesc(Arrays.stream(ProductStatusEnum.values())
                .filter(status -> status.getCode().equals(productVO.getStatus())).map(ProductStatusEnum::getDesc).findFirst().orElse("未知状态"));
    }

    /**
     * 生成端隔离的图片访问地址
     */
    private String imageUrl(String imageId, boolean publicOnly) {
        return "/api/" + (publicOnly ? "h5" : "admin") + "/product/image/" + imageId;
    }

    /**
     * 判断轮播图是否关联商品
     */
    private boolean hasLinkedProduct(String productId) {
        return StringUtils.hasText(productId) && !"0".equals(productId);
    }

    /**
     * 判断轮播关联商品是否对 H5 可见
     */
    private boolean publicProductExists(String productId) {
        try {
            detail(productId, true);
            return true;
        } catch (BusinessException exception) {
            return false;
        }
    }

    /**
     * 检查商品存在并锁定其写入
     */
    private void requireProduct(String productId) {
        if (productMapper.lockProduct(productId) == null) {
            throw new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND);
        }
    }

    /**
     * 校验条件更新结果，避免多 Pod 覆盖编辑
     */
    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(ProductErrorCode.VERSION_CONFLICT);
        }
    }

    /**
     * 生成字符串形式的雪花标识
     */
    private String newId() {
        return Long.toString(IdGenerator.nextId());
    }
}
