package com.shiwu.mall.member.service;

import java.util.List;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberEngagementQueryRequest;
import com.shiwu.mall.member.dto.request.MemberFavoriteRequest;
import com.shiwu.mall.member.dto.vo.MemberEngagementPageVO;
import com.shiwu.mall.member.dto.vo.MemberEngagementVO;
import com.shiwu.mall.member.dto.vo.MemberProductStateVO;
import com.shiwu.mall.member.entity.MemberEngagement;
import com.shiwu.mall.member.exception.MemberEngagementErrorCode;
import com.shiwu.mall.member.mapper.MemberEngagementMapper;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.service.ProductService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 在共享会员父行锁内维护收藏目标状态和最近一百件浏览商品
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberEngagementService {

    private final MemberEngagementMapper memberEngagementMapper;
    private final MemberResourceMapper memberResourceMapper;
    private final ProductService productService;

    /**
     * 返回当前会话会员的收藏状态
     */
    public MemberProductStateVO state(String memberId, String productId) {
        validateProductId(productId);
        MemberProductStateVO stateVO = new MemberProductStateVO();
        stateVO.setFavorited(memberEngagementMapper.find(memberId, productId, false) != null);
        return stateVO;
    }

    /**
     * 设置明确收藏目标状态，重放不改变创建时间且取消失效商品仍然允许
     */
    @Transactional
    public void favorite(String memberId, MemberFavoriteRequest input) {
        lock(memberId);
        if (input == null || input.getFavorited() == null) {
            throw new BusinessException(MemberEngagementErrorCode.INVALID_REQUEST);
        }
        validateProductId(input.getProductId());
        if (!input.getFavorited()) {
            memberEngagementMapper.remove(memberId, input.getProductId(), false);
            log.info("[会员收藏处理]取消收藏完成, memberId={}, productId={}", memberId, input.getProductId());
            return;
        }
        if (memberEngagementMapper.find(memberId, input.getProductId(), false) != null) {
            return;
        }
        if (memberEngagementMapper.count(memberId, false) >= 500) {
            throw new BusinessException(MemberEngagementErrorCode.FAVORITE_LIMIT);
        }
        ProductVO productVO = requirePublicProduct(input.getProductId());
        insert(snapshot(memberId, productVO), false);
        log.info("[会员收藏处理]收藏商品完成, memberId={}, productId={}", memberId, input.getProductId());
    }

    /**
     * 写入或刷新浏览快照，并按访问时间与 ID 裁剪超额记录
     */
    @Transactional
    public void visit(String memberId, String productId) {
        lock(memberId);
        validateProductId(productId);
        ProductVO productVO = requirePublicProduct(productId);
        MemberEngagement item = snapshot(memberId, productVO);
        if (memberEngagementMapper.find(memberId, productId, true) == null) {
            insert(item, true);
        } else {
            memberEngagementMapper.revisit(item);
        }
        List<String> ids = memberEngagementMapper.overflow(memberId);
        for (String id : ids) {
            memberEngagementMapper.removeBrowse(memberId, id);
        }
        log.info("[会员浏览处理]记录浏览完成, memberId={}, productId={}", memberId, productId);
    }

    /**
     * 查询当前会员收藏或浏览，失效记录使用名称快照但不绕过图片公开授权
     */
    @Transactional(readOnly = true)
    public MemberEngagementPageVO page(String memberId, MemberEngagementQueryRequest input, boolean history) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100) {
            throw new BusinessException(MemberEngagementErrorCode.INVALID_REQUEST);
        }
        MemberEngagementPageVO pageVO = new MemberEngagementPageVO();
        pageVO.setRecords(memberEngagementMapper.page(memberId, history,
                (long) (input.getPage() - 1) * input.getPageSize(), input.getPageSize()).stream().map(this::decorate).toList());
        pageVO.setTotal(memberEngagementMapper.count(memberId, history));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 幂等移除当前会员指定浏览记录
     */
    @Transactional
    public void removeHistory(String memberId, String productId) {
        lock(memberId);
        validateProductId(productId);
        memberEngagementMapper.remove(memberId, productId, true);
        log.info("[会员浏览处理]删除浏览完成, memberId={}, productId={}", memberId, productId);
    }

    /**
     * 与新增浏览共享父行锁，幂等清空当前会员浏览
     */
    @Transactional
    public void clearHistory(String memberId) {
        lock(memberId);
        memberEngagementMapper.clearHistory(memberId);
        log.info("[会员浏览处理]清空浏览完成, memberId={}", memberId);
    }

    private void lock(String memberId) {
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(MemberEngagementErrorCode.MEMBER_NOT_FOUND);
        }
    }

    private void validateProductId(String productId) {
        if (productId == null || !productId.matches("[1-9][0-9]{0,18}")) {
            throw new BusinessException(MemberEngagementErrorCode.INVALID_REQUEST);
        }
        try {
            Long.parseLong(productId);
        } catch (NumberFormatException exception) {
            throw new BusinessException(MemberEngagementErrorCode.INVALID_REQUEST);
        }
    }

    private ProductVO publicProduct(String productId) {
        try {
            return productService.detail(productId, true);
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == ProductErrorCode.PRODUCT_NOT_FOUND) {
                return null;
            }
            throw exception;
        }
    }

    private ProductVO requirePublicProduct(String productId) {
        ProductVO productVO = publicProduct(productId);
        if (productVO == null) {
            throw new BusinessException(MemberEngagementErrorCode.PRODUCT_UNAVAILABLE);
        }
        return productVO;
    }

    private MemberEngagement snapshot(String memberId, ProductVO productVO) {
        MemberEngagement item = new MemberEngagement();
        item.setId(Long.toString(IdGenerator.nextId()));
        item.setMemberId(memberId);
        item.setProductId(productVO.getId());
        item.setProductName(productVO.getName());
        item.setCoverId(productVO.getCoverId());
        return item;
    }

    private void insert(MemberEngagement item, boolean history) {
        try {
            memberEngagementMapper.insert(item, history);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(MemberEngagementErrorCode.STATE_CONFLICT);
        }
    }

    private MemberEngagementVO decorate(MemberEngagement item) {
        MemberEngagementVO itemVO = new MemberEngagementVO();
        itemVO.setProductId(item.getProductId());
        itemVO.setName(item.getProductName() == null ? "商品" : item.getProductName());
        itemVO.setCoverUrl(publicCover(item.getCoverId()));
        itemVO.setPrice(0);
        itemVO.setValid(false);
        itemVO.setInvalidReason("商品不存在或已下架");
        itemVO.setVisitedTime(item.getVisitedTime());
        itemVO.setCreateTime(item.getCreateTime());
        itemVO.setUpdateTime(item.getUpdateTime());
        ProductVO productVO = publicProduct(item.getProductId());
        if (productVO != null) {
            itemVO.setName(productVO.getName());
            itemVO.setCoverUrl(publicCover(productVO.getCoverId()));
            itemVO.setPrice(productVO.getPrice() == null ? 0 : productVO.getPrice());
            itemVO.setValid(true);
            itemVO.setInvalidReason("");
        }
        return itemVO;
    }

    private String publicCover(String imageId) {
        if (imageId == null || "0".equals(imageId)) {
            return "";
        }
        try {
            productService.requirePublicImage(imageId);
            return "/api/h5/product/image/" + imageId;
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == ProductErrorCode.IMAGE_NOT_FOUND) {
                return "";
            }
            throw exception;
        }
    }
}
