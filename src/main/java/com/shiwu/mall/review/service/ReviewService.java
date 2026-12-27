package com.shiwu.mall.review.service;

import java.util.List;
import java.util.Objects;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.product.service.ProductService;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewSubmitRequest;
import com.shiwu.mall.review.dto.vo.PublicReviewPageVO;
import com.shiwu.mall.review.dto.vo.ReviewEligibleItemVO;
import com.shiwu.mall.review.dto.vo.ReviewPageVO;
import com.shiwu.mall.review.entity.ReviewRecord;
import com.shiwu.mall.review.exception.ReviewErrorCode;
import com.shiwu.mall.review.mapper.ReviewMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 本人订单明细评价及公开评价安全查询
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewMapper reviewMapper;
    private final OrderMapper orderMapper;
    private final ProductService productService;

    /**
     * 仅查询本人已完成订单，封面沿用订单归属路径
     */
    @Transactional
    public List<ReviewEligibleItemVO> eligible(String memberId, String orderId) {
        ownedCompleted(memberId, orderId);
        return orderMapper.items(orderId).stream().map(item -> {
            ReviewEligibleItemVO eligibleItemVO = new ReviewEligibleItemVO();
            eligibleItemVO.setOrderItemId(item.getId());
            eligibleItemVO.setProductId(item.getProductId());
            eligibleItemVO.setName(item.getName());
            eligibleItemVO.setSkuName(item.getSkuName());
            eligibleItemVO.setCoverUrl(item.getImageId() == null || "0".equals(item.getImageId()) ? ""
                    : "/api/h5/order/image/" + item.getId());
            eligibleItemVO.setReviewed(reviewMapper.byItem(item.getId()) != null);
            return eligibleItemVO;
        }).toList();
    }

    /**
     * 先锁父订单再读取明细和已有评价，同内容重放返回原标识
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String submit(String memberId, ReviewSubmitRequest input) {
        if (input == null || input.getRating() == null || input.getRating() < 1 || input.getRating() > 5) {
            ReviewValidation.invalid();
        }
        ReviewValidation.id(input.getOrderItemId());
        String content = ReviewValidation.text(input.getContent(), 1000);
        String orderId = orderMapper.itemOrderId(input.getOrderItemId());
        if (orderId == null) {
            throw new BusinessException(ReviewErrorCode.ORDER_NOT_FOUND);
        }
        ownedCompleted(memberId, orderId);
        OrderItemVO itemVO = orderMapper.items(orderId).stream().filter(item -> input.getOrderItemId().equals(item.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ReviewErrorCode.ORDER_NOT_FOUND));
        // 同订单提交由父行锁串行化，查询缺失评价不加锁，避免首次插入间隙锁
        ReviewRecord existing = reviewMapper.byItem(itemVO.getId());
        if (existing != null) {
            if (!Objects.equals(input.getRating(), existing.getRating()) || !content.equals(existing.getContent())) {
                throw new BusinessException(ReviewErrorCode.REQUEST_CONFLICT);
            }
            return existing.getId();
        }
        ReviewRecord item = new ReviewRecord();
        item.setId(Long.toString(IdGenerator.nextId()));
        item.setMemberId(memberId);
        item.setOrderId(orderId);
        item.setOrderItemId(itemVO.getId());
        item.setProductId(itemVO.getProductId());
        item.setProductName(itemVO.getName());
        item.setSkuName(itemVO.getSkuName());
        item.setNickname(maskNickname(reviewMapper.nickname(memberId)));
        item.setRating(input.getRating());
        item.setContent(content);
        try {
            if (reviewMapper.insert(item) != 1) {
                throw new BusinessException(ReviewErrorCode.REQUEST_CONFLICT);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ReviewErrorCode.REQUEST_CONFLICT);
        }
        log.info("[商品评价处理]提交评价完成, memberId={}, orderId={}, orderItemId={}, reviewId={}",
                memberId, orderId, itemVO.getId(), item.getId());
        return item.getId();
    }

    /**
     * 本人历史评价包含隐藏记录，商品失效不影响查询
     */
    @Transactional(readOnly = true)
    public ReviewPageVO mine(String memberId, ReviewQueryRequest input) {
        ReviewValidation.id(memberId);
        ReviewValidation.page(input);
        ReviewPageVO pageVO = new ReviewPageVO();
        pageVO.setRecords(reviewMapper.mine(memberId, (long) (input.getPage() - 1) * input.getPageSize(), input.getPageSize()));
        pageVO.getRecords().forEach(ReviewValidation::decorate);
        pageVO.setTotal(reviewMapper.mineCount(memberId));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 当前公开商品才允许读取评价，实时聚合仅包含展示记录
     */
    @Transactional(readOnly = true)
    public PublicReviewPageVO product(String productId, ReviewQueryRequest input) {
        ReviewValidation.id(productId);
        ReviewValidation.page(input);
        productService.detail(productId, true);
        PublicReviewPageVO pageVO = new PublicReviewPageVO();
        pageVO.setRecords(reviewMapper.publicPage(productId, (long) (input.getPage() - 1) * input.getPageSize(), input.getPageSize()));
        pageVO.setTotal(reviewMapper.publicCount(productId));
        pageVO.setReviewCount(pageVO.getTotal());
        pageVO.setAverageRating(reviewMapper.average(productId));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    private void ownedCompleted(String memberId, String orderId) {
        ReviewValidation.id(memberId);
        ReviewValidation.id(orderId);
        OrderVO orderVO = orderMapper.detail(orderId, true);
        if (orderVO == null || !memberId.equals(orderVO.getMemberId())) {
            throw new BusinessException(ReviewErrorCode.ORDER_NOT_FOUND);
        }
        if (!OrderStatusEnum.COMPLETED.getCode().equals(orderVO.getStatus())) {
            throw new BusinessException(ReviewErrorCode.ORDER_NOT_COMPLETED);
        }
    }

    private String maskNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            return "匿名会员";
        }
        String trimmed = nickname.trim();
        return new String(Character.toChars(trimmed.codePointAt(0))) + "***";
    }
}
