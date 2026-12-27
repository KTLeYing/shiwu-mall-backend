package com.shiwu.mall.cart.service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import com.shiwu.mall.cart.dto.request.CartAddRequest;
import com.shiwu.mall.cart.dto.request.CartUpdateRequest;
import com.shiwu.mall.cart.dto.vo.CartItemVO;
import com.shiwu.mall.cart.dto.vo.CartVO;
import com.shiwu.mall.cart.exception.CartErrorCode;
import com.shiwu.mall.cart.mapper.CartMapper;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以共享会员行锁协调购物车写入并实时校验商品状态
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartService {

    private final CartMapper cartMapper;
    private final MemberResourceMapper memberResourceMapper;
    private final ProductService productService;

    /**
     * 复购单项使用保存点，业务失败仅回滚当前条目
     */
    @Transactional(propagation = Propagation.NESTED)
    public String addForRebuy(String memberId, CartAddRequest input) {
        return add(memberId, input);
    }

    /**
     * 返回实时商品信息以及有效已选汇总
     */
    public CartVO list(String memberId) {
        List<CartItemVO> items = cartMapper.list(memberId);
        CartVO cartVO = new CartVO();
        for (CartItemVO item : items) {
            decorate(item);
            cartVO.setTotalQuantity(cartVO.getTotalQuantity() + item.getQuantity());
            if (Boolean.TRUE.equals(item.getSelected()) && Boolean.TRUE.equals(item.getValid())) {
                cartVO.setSelectedQuantity(cartVO.getSelectedQuantity() + item.getQuantity());
                cartVO.setSelectedAmount(cartVO.getSelectedAmount() + (long) item.getPrice() * item.getQuantity());
            }
        }
        cartVO.setItems(items);
        return cartVO;
    }

    /**
     * 合并相同规格新增数量并校验累计数量与库存
     */
    @Transactional
    public String add(String memberId, CartAddRequest input) {
        lock(memberId);
        quantity(input.getQuantity());
        String productId = cartMapper.productId(input.getSkuId());
        ProductVO productVO = available(productId, input.getSkuId());
        CartItemVO current = cartMapper.bySku(memberId, input.getSkuId());
        int total = input.getQuantity() + (current == null ? 0 : current.getQuantity());
        quantity(total);
        stock(productVO, total);
        String id;
        try {
            if (current == null) {
                if (cartMapper.list(memberId).size() >= 100) {
                    throw new BusinessException(CartErrorCode.CART_LIMIT);
                }
                id = Long.toString(IdGenerator.nextId());
                cartMapper.insert(id, memberId, productId, input.getSkuId(), total);
            } else {
                id = current.getId();
                changed(cartMapper.update(memberId, id, total, current.getVersion()));
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(CartErrorCode.VERSION_CONFLICT);
        }
        log.info("[购物车处理]添加商品完成, memberId={}, cartItemId={}, quantity={}", memberId, id, total);
        return id;
    }

    /**
     * 按版本修改自有条目数量
     */
    @Transactional
    public void update(String memberId, CartUpdateRequest input) {
        lock(memberId);
        quantity(input.getQuantity());
        CartItemVO current = ownedItems(memberId, List.of(input.getId())).get(0);
        ProductVO productVO = available(current.getProductId(), current.getSkuId());
        stock(productVO, input.getQuantity());
        changed(cartMapper.update(memberId, input.getId(), input.getQuantity(), input.getVersion()));
        log.info("[购物车处理]修改数量完成, memberId={}, cartItemId={}, quantity={}", memberId, input.getId(), input.getQuantity());
    }

    /**
     * 批量修改自有条目的选中状态
     */
    @Transactional
    public void select(String memberId, List<String> ids, Boolean selected) {
        lock(memberId);
        ownedItems(memberId, ids);
        if (selected == null) {
            throw new BusinessException(CartErrorCode.SELECTION_INVALID);
        }
        cartMapper.select(memberId, ids, selected);
        log.info("[购物车处理]批量选择完成, memberId={}, itemCount={}, selected={}", memberId, ids.size(), selected);
    }

    /**
     * 批量删除自有购物车条目
     */
    @Transactional
    public void remove(String memberId, List<String> ids) {
        lock(memberId);
        ownedItems(memberId, ids);
        cartMapper.remove(memberId, ids);
        log.info("[购物车处理]移除商品完成, memberId={}, itemCount={}", memberId, ids.size());
    }

    /**
     * 在会员锁内返回全部归属当前会员且已选有效的结算条目
     */
    @Transactional
    public List<CartItemVO> selected(String memberId, List<String> ids) {
        lock(memberId);
        List<CartItemVO> items = ownedItems(memberId, ids);
        for (CartItemVO item : items) {
            decorate(item);
            if (!Boolean.TRUE.equals(item.getSelected()) || !Boolean.TRUE.equals(item.getValid())) {
                throw new BusinessException(CartErrorCode.SELECTION_INVALID);
            }
        }
        return items;
    }

    /**
     * 结算提交在商品锁内自行读取权威目录，仅校验购物车归属、选择状态和数量
     */
    @Transactional
    public List<CartItemVO> selectedForCheckout(String memberId, List<String> ids) {
        lock(memberId);
        List<CartItemVO> items = ownedItems(memberId, ids);
        for (CartItemVO item : items) {
            if (!Boolean.TRUE.equals(item.getSelected()) || item.getQuantity() == null
                    || item.getQuantity() < 1 || item.getQuantity() > 99) {
                throw new BusinessException(CartErrorCode.SELECTION_INVALID);
            }
        }
        return items;
    }

    /**
     * 结算方须在同一事务校验已选条目和数量后消费购物车条目
     */
    @Transactional
    public void consume(String memberId, List<String> ids) {
        remove(memberId, ids);
    }

    private void lock(String memberId) {
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(CartErrorCode.MEMBER_NOT_FOUND);
        }
    }

    private List<CartItemVO> ownedItems(String memberId, List<String> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(Objects::isNull)
                || new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException(CartErrorCode.SELECTION_INVALID);
        }
        List<CartItemVO> items = cartMapper.list(memberId).stream().filter(item -> ids.contains(item.getId())).toList();
        if (items.size() != ids.size()) {
            throw new BusinessException(CartErrorCode.ITEM_NOT_FOUND);
        }
        return items;
    }

    private ProductVO available(String productId, String skuId) {
        if (productId == null) {
            throw new BusinessException(CartErrorCode.PRODUCT_UNAVAILABLE);
        }
        try {
            ProductVO productVO = productService.sku(productId, skuId);
            if (!Objects.equals(skuId, productVO.getSkuId())) {
                throw new BusinessException(CartErrorCode.PRODUCT_UNAVAILABLE);
            }
            return productVO;
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == ProductErrorCode.PRODUCT_NOT_FOUND) {
                throw new BusinessException(CartErrorCode.PRODUCT_UNAVAILABLE);
            }
            throw exception;
        }
    }

    private void decorate(CartItemVO item) {
        item.setSelected(Boolean.TRUE.equals(item.getSelected()));
        item.setQuantity(item.getQuantity() == null ? 0 : item.getQuantity());
        item.setValid(false);
        item.setInvalidReason("商品不存在或已下架");
        item.setName("商品已失效");
        item.setSubtitle("");
        item.setCoverUrl("");
        item.setPrice(0);
        item.setStock(0);
        ProductVO productVO;
        try {
            productVO = productService.sku(item.getProductId(), item.getSkuId());
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == ProductErrorCode.PRODUCT_NOT_FOUND) {
                return;
            }
            throw exception;
        }
        if (!Objects.equals(item.getSkuId(), productVO.getSkuId())) {
            return;
        }
        item.setSkuName(productVO.getSkuName());
        item.setName(productVO.getName() == null ? "商品" : productVO.getName());
        item.setSubtitle(productVO.getSubtitle() == null ? "" : productVO.getSubtitle());
        item.setCoverUrl(productVO.getCoverUrl() == null ? "" : productVO.getCoverUrl());
        item.setPrice(productVO.getPrice() == null ? 0 : productVO.getPrice());
        item.setStock(productVO.getStock() == null ? 0 : productVO.getStock());
        boolean valid = item.getQuantity() != null && item.getQuantity() >= 1 && item.getQuantity() <= 99
                && productVO.getStock() != null && item.getQuantity() <= productVO.getStock()
                && productVO.getPrice() != null && productVO.getPrice() >= 0;
        item.setValid(valid);
        item.setInvalidReason(valid ? "" : "商品库存不足或数量无效");
    }

    private void quantity(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > 99) {
            throw new BusinessException(CartErrorCode.QUANTITY_INVALID);
        }
    }

    private void stock(ProductVO productVO, int quantity) {
        if (productVO.getStock() == null || productVO.getStock() < quantity) {
            throw new BusinessException(CartErrorCode.STOCK_INSUFFICIENT);
        }
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(CartErrorCode.VERSION_CONFLICT);
        }
    }
}
