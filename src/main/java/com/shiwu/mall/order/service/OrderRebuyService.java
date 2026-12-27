package com.shiwu.mall.order.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.order.dto.request.OrderRebuyRequest;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.dto.vo.OrderRebuyItemVO;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.entity.OrderRebuy;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.order.mapper.OrderRebuyMapper;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 按会员串行化复购，保存点隔离单项业务失败并持久化幂等结果
 */
@Service
@RequiredArgsConstructor
public class OrderRebuyService {

    private final MemberResourceMapper memberResourceMapper;
    private final OrderRebuyMapper orderRebuyMapper;
    private final OrderMapper orderMapper;
    private final CartService cartService;
    private final ObjectMapper objectMapper;
    private final SqlSessionTemplate sqlSessionTemplate;
    private final Validator validator;

    /**
     * 当前商品状态重新校验，系统异常令购物车和结果整体回滚
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<OrderRebuyItemVO> rebuy(String memberId, OrderRebuyRequest input) {
        if (input == null || !validator.validate(input).isEmpty()) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(OrderErrorCode.MEMBER_NOT_FOUND);
        }
        OrderRebuy existing = orderRebuyMapper.byRequest(memberId, input.getRequestKey());
        if (existing != null) {
            if (!input.getId().equals(existing.getOrderId())) {
                throw new BusinessException(OrderErrorCode.REQUEST_CONFLICT);
            }
            return objectMapper.readValue(existing.getResultJson(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, OrderRebuyItemVO.class));
        }
        OrderVO orderVO = orderMapper.detail(input.getId(), false);
        if (orderVO == null || !memberId.equals(orderVO.getMemberId())) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        List<OrderItemVO> items = orderMapper.items(input.getId());
        Set<String> skuIds = new HashSet<>();
        if (items.isEmpty() || items.stream().anyMatch(item -> item.getSkuId() == null || !skuIds.add(item.getSkuId()))) {
            throw new IllegalStateException("订单规格快照无效");
        }
        List<OrderRebuyItemVO> results = new ArrayList<>();
        for (OrderItemVO item : items) {
            OrderRebuyItemVO result = new OrderRebuyItemVO();
            result.setSkuId(item.getSkuId());
            result.setName(item.getName());
            result.setQuantity(item.getQuantity());
            CartAddRequest cartAddRequest = new CartAddRequest();
            cartAddRequest.setSkuId(item.getSkuId());
            cartAddRequest.setQuantity(item.getQuantity());
            try {
                cartService.addForRebuy(memberId, cartAddRequest);
                result.setCode(0);
                result.setMessage("加入购物车成功");
            } catch (BusinessException exception) {
                result.setCode(exception.getErrorCode().getCode());
                result.setMessage(exception.getErrorCode().getMessage());
            } finally {
                // JDBC 保存点回滚不会清除 MyBatis 一级缓存，下一项必须重新读取
                sqlSessionTemplate.clearCache();
            }
            results.add(result);
        }
        try {
            orderRebuyMapper.insert(Long.toString(IdGenerator.nextId()), memberId, input.getRequestKey(), input.getId(),
                    objectMapper.writeValueAsString(results));
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(OrderErrorCode.REQUEST_CONFLICT);
        }
        return results;
    }
}
