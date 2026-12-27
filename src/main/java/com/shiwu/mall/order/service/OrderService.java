package com.shiwu.mall.order.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.shiwu.mall.cart.dto.vo.CartItemVO;
import com.shiwu.mall.cart.service.CartService;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.coupon.dto.vo.MemberCouponVO;
import com.shiwu.mall.coupon.service.CouponService;
import com.shiwu.mall.inventory.exception.InventoryErrorCode;
import com.shiwu.mall.inventory.mapper.InventoryMapper;
import com.shiwu.mall.inventory.service.InventoryService;
import com.shiwu.mall.member.dto.vo.AddressVO;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.member.service.MemberAddressService;
import com.shiwu.mall.order.dto.request.OrderCheckoutRequest;
import com.shiwu.mall.order.dto.request.OrderItemRequest;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.dto.vo.OrderOptionVO;
import com.shiwu.mall.order.dto.vo.OrderPageVO;
import com.shiwu.mall.order.dto.vo.OrderPreviewVO;
import com.shiwu.mall.order.dto.vo.OrderVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.service.ProductImageService;
import com.shiwu.mall.product.service.ProductService;
import com.shiwu.mall.refund.dto.vo.RefundVO;
import com.shiwu.mall.refund.enums.RefundStatusEnum;
import com.shiwu.mall.refund.mapper.RefundMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 原子创建订单快照、预占库存和消费购物车，并以订单行锁裁决状态变化
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OrderService {

    private final OrderMapper orderMapper;
    private final InventoryMapper inventoryMapper;
    private final MemberResourceMapper memberResourceMapper;
    private final MemberAddressService memberAddressService;
    private final ProductService productService;
    private final ProductImageService productImageService;
    private final InventoryService inventoryService;
    private final CartService cartService;
    private final RefundMapper refundMapper;
    private final CouponService couponService;

    /**
     * 实时试算，不预占库存
     */
    @Transactional
    public OrderPreviewVO preview(String memberId, OrderCheckoutRequest input) {
        validate(input, false);
        return calculate(memberId, input, null);
    }

    /**
     * 会员共享行锁保证跨实例幂等，重放先于地址购物车与商品状态校验
     */
    @Transactional
    public String create(String memberId, OrderCheckoutRequest input) {
        validate(input, true);
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(OrderErrorCode.MEMBER_NOT_FOUND);
        }
        String fingerprint = fingerprint(input);
        OrderVO existing = orderMapper.byRequest(memberId, input.getRequestKey());
        if (existing != null) {
            if (!fingerprint.equals(existing.getRequestFingerprint())) {
                throw new BusinessException(OrderErrorCode.REQUEST_CONFLICT);
            }
            return existing.getId();
        }
        Map<String, ProductVO> products = inventoryService.lockForOrder(input.getItems().stream().map(OrderItemRequest::getSkuId).toList());
        OrderPreviewVO previewVO = calculate(memberId, input, products);
        if (!input.getExpectedAmount().equals(previewVO.getPayAmount())) {
            throw new BusinessException(OrderErrorCode.PRICE_CHANGED);
        }
        AddressVO addressVO = previewVO.getAddress();
        if (input.getAddressVersion() == null || !input.getAddressVersion().equals(addressVO.getVersion())) {
            throw new BusinessException(OrderErrorCode.ADDRESS_CHANGED);
        }
        OrderVO orderVO = new OrderVO();
        orderVO.setId(newId());
        orderVO.setOrderNo("SW" + orderVO.getId());
        orderVO.setMemberId(memberId);
        orderVO.setRequestKey(input.getRequestKey());
        orderVO.setRequestFingerprint(fingerprint);
        orderVO.setStatus(OrderStatusEnum.PENDING_PAYMENT.getCode());
        orderVO.setTotalAmount(previewVO.getTotalAmount());
        orderVO.setShippingAmount(previewVO.getShippingAmount());
        orderVO.setPayAmount(previewVO.getPayAmount());
        orderVO.setCouponId(input.getCouponId() == null ? "" : input.getCouponId());
        orderVO.setCouponName(previewVO.getCouponName());
        orderVO.setDiscountAmount(previewVO.getDiscountAmount());
        if (input.getCouponId() != null) {
            couponService.lockForOrder(memberId, input.getCouponId(), orderVO.getId());
        }
        orderVO.setRecipient(addressVO.getRecipient());
        orderVO.setPhone(addressVO.getPhone());
        orderVO.setAddressText(String.join(" ", addressVO.getProvince(), addressVO.getCity(), addressVO.getDistrict(), addressVO.getDetailAddress()));
        orderVO.setRemark(remark(input));
        orderVO.setExpiresTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30));
        try {
            orderMapper.insert(orderVO, memberId);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(OrderErrorCode.REQUEST_CONFLICT);
        }
        for (OrderItemVO item : previewVO.getItems()) {
            item.setId(newId());
            orderMapper.insertItem(orderVO.getId(), item, memberId);
        }
        inventoryService.reserve(orderVO.getId(), previewVO.getItems(), memberId);
        if (!cartIds(input).isEmpty()) {
            cartService.consume(memberId, cartIds(input));
        }
        operation(orderVO.getId(), "CREATE", "提交订单", memberId);
        log.info("[订单处理]创建订单完成, orderId={}, memberId={}, payAmount={}", orderVO.getId(), memberId, orderVO.getPayAmount());
        return orderVO.getId();
    }

    /**
     * 查询会员或后台订单列表，会员筛选始终附加当前会员条件
     */
    public OrderPageVO page(String memberId, OrderQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100
                || (input.getStartTime() != null && input.getEndTime() != null && input.getStartTime().isAfter(input.getEndTime()))) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
        OrderPageVO pageVO = new OrderPageVO();
        pageVO.setRecords(orderMapper.page(input, memberId, (long) (input.getPage() - 1) * input.getPageSize()));
        for (OrderVO orderVO : pageVO.getRecords()) {
            decorate(orderVO, memberId != null);
        }
        pageVO.setTotal(orderMapper.count(input, memberId));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 查询订单和独立商品地址快照，会员调用校验归属
     */
    public OrderVO detail(String memberId, String id) {
        OrderVO orderVO = requireOrder(orderMapper.detail(id, false), memberId);
        decorate(orderVO, memberId != null);
        orderVO.setOperations(orderMapper.operations(id));
        return orderVO;
    }

    /**
     * 锁定订单供后续支付发货关闭事务复用，调用者必须在同一事务完成状态和库存处理
     */
    @Transactional
    public OrderVO locked(String id) {
        return requireOrder(orderMapper.detail(id, true), null);
    }

    /**
     * 取消待支付订单，重复取消幂等且预占只释放一次
     */
    @Transactional
    public void cancel(String memberId, String id) {
        OrderVO orderVO = requireOrder(orderMapper.detail(id, true), memberId);
        if (OrderStatusEnum.CANCELLED.getCode().equals(orderVO.getStatus())) {
            return;
        }
        transition(orderVO, OrderStatusEnum.PENDING_PAYMENT, OrderStatusEnum.CANCELLED, memberId);
        inventoryService.release(id, memberId);
        couponService.finish(orderVO, false, memberId);
        operation(id, "CANCEL", "会员取消订单", memberId);
        log.info("[订单处理]取消订单完成, orderId={}, memberId={}", id, memberId);
    }

    /**
     * 在已锁定订单上执行条件状态更新，供后续生命周期服务复用
     */
    @Transactional
    public void transition(OrderVO lockedOrder, OrderStatusEnum expected, OrderStatusEnum target, String operatorId) {
        if (!expected.getCode().equals(lockedOrder.getStatus())
                || orderMapper.changeStatus(lockedOrder.getId(), expected.getCode(), target.getCode(), operatorId) != 1) {
            throw new BusinessException(OrderErrorCode.STATE_CONFLICT);
        }
        lockedOrder.setStatus(target.getCode());
    }

    /**
     * 在生命周期事务中追加订单操作历史
     */
    @Transactional
    public void operation(String orderId, String action, String description, String operatorId) {
        orderMapper.insertOperation(newId(), orderId, action, description, operatorId);
    }

    /**
     * 历史图片仅按订单行归属读取，不依赖商品是否仍公开
     */
    public ProductImage image(String memberId, String itemId) {
        String orderId = orderMapper.itemOrderId(itemId);
        if (orderId == null) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        requireOrder(orderMapper.detail(orderId, false), memberId);
        OrderItemVO item = orderMapper.items(orderId).stream().filter(line -> line.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        return productImageService.image(item.getImageId());
    }

    /**
     * 两端复用同一组订单状态选项
     */
    public List<OrderOptionVO> options() {
        return Arrays.stream(OrderStatusEnum.values()).map(status -> {
            OrderOptionVO optionVO = new OrderOptionVO();
            optionVO.setCode(status.getCode());
            optionVO.setDesc(status.getDesc());
            return optionVO;
        }).toList();
    }

    private OrderPreviewVO calculate(String memberId, OrderCheckoutRequest input, Map<String, ProductVO> lockedProducts) {
        AddressVO addressVO = memberAddressService.owned(memberId, input.getAddressId());
        if (!cartIds(input).isEmpty()) {
            List<CartItemVO> cartItems = lockedProducts == null ? cartService.selected(memberId, cartIds(input))
                    : cartService.selectedForCheckout(memberId, cartIds(input));
            if (cartItems.size() != input.getItems().size() || cartItems.stream().anyMatch(cartItem -> input.getItems().stream()
                    .noneMatch(item -> item.getSkuId().equals(cartItem.getSkuId()) && item.getQuantity().equals(cartItem.getQuantity())))) {
                throw new BusinessException(OrderErrorCode.CART_MISMATCH);
            }
        }
        long total = 0;
        List<OrderItemVO> items = new ArrayList<>();
        for (OrderItemRequest line : input.getItems().stream().sorted(Comparator.comparing(item -> Long.valueOf(item.getSkuId()))).toList()) {
            ProductVO productVO;
            if (lockedProducts != null) {
                productVO = lockedProducts.get(line.getSkuId());
            } else {
                String productId = inventoryMapper.productId(line.getSkuId());
                if (productId == null) {
                    throw new BusinessException(OrderErrorCode.PRODUCT_UNAVAILABLE);
                }
                productVO = productService.sku(productId, line.getSkuId());
            }
            if (productVO == null || productVO.getPrice() == null || productVO.getPrice() < 0 || productVO.getStock() == null
                    || productVO.getStock() < line.getQuantity() || !line.getSkuId().equals(productVO.getSkuId())) {
                throw new BusinessException(InventoryErrorCode.STOCK_INSUFFICIENT);
            }
            OrderItemVO item = new OrderItemVO();
            item.setProductId(productVO.getId());
            item.setSkuId(line.getSkuId());
            item.setSkuName(productVO.getSkuName());
            item.setName(productVO.getName());
            item.setImageId(productVO.getCoverId());
            item.setCoverUrl(productVO.getCoverId() == null ? "" : "/api/h5/product/image/" + productVO.getCoverId());
            item.setPrice(productVO.getPrice().longValue());
            item.setQuantity(line.getQuantity());
            try {
                item.setAmount(Math.multiplyExact(item.getPrice(), line.getQuantity().longValue()));
                total = Math.addExact(total, item.getAmount());
            } catch (ArithmeticException exception) {
                throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
            }
            items.add(item);
        }
        OrderPreviewVO previewVO = new OrderPreviewVO();
        previewVO.setAddress(addressVO);
        previewVO.setItems(items);
        previewVO.setTotalAmount(total);
        previewVO.setShippingAmount(0L);
        previewVO.setPayAmount(total);
        if (input.getCouponId() != null) {
            MemberCouponVO couponVO = couponService.quote(memberId, input.getCouponId(), total, lockedProducts != null);
            previewVO.setDiscountAmount(couponVO.getDiscountAmount());
            previewVO.setCouponName(couponVO.getName());
            previewVO.setPayAmount(total - couponVO.getDiscountAmount());
        }
        return previewVO;
    }

    private void validate(OrderCheckoutRequest input, boolean create) {
        if (input == null || (input.getCouponId() != null && !validId(input.getCouponId())) || !validId(input.getAddressId()) || input.getItems() == null || input.getItems().isEmpty()
                || input.getItems().size() > 100 || (input.getRemark() != null && input.getRemark().length() > 256)
                || (input.getAddressVersion() != null && input.getAddressVersion() < 0)
                || (create && (input.getExpectedAmount() == null || input.getExpectedAmount() < 0
                || input.getRequestKey() == null || input.getRequestKey().isBlank() || input.getRequestKey().length() > 128))) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
        Set<String> skuIds = new HashSet<>();
        for (OrderItemRequest item : input.getItems()) {
            if (item == null || !validId(item.getSkuId()) || item.getQuantity() == null || item.getQuantity() < 1
                    || item.getQuantity() > 99 || !skuIds.add(item.getSkuId())) {
                throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
            }
        }
        List<String> ids = cartIds(input);
        if (ids.size() > 100 || ids.stream().anyMatch(id -> !validId(id)) || new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
    }

    private boolean validId(String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) {
            return false;
        }
        try {
            return Long.parseLong(id) > 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private String fingerprint(OrderCheckoutRequest input) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, input.getAddressId());
        append(canonical, input.getAddressVersion() == null ? "NULL" : input.getAddressVersion().toString());
        append(canonical, input.getExpectedAmount().toString());
        append(canonical, remark(input));
        if (input.getCouponId() != null) {
            append(canonical, "COUPON");
            append(canonical, input.getCouponId());
        }
        for (OrderItemRequest item : input.getItems().stream().sorted(Comparator.comparing(OrderItemRequest::getSkuId)).toList()) {
            append(canonical, item.getSkuId());
            append(canonical, item.getQuantity().toString());
        }
        append(canonical, "CART");
        for (String id : cartIds(input).stream().sorted().toList()) {
            append(canonical, id);
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("运行环境缺少标准摘要算法", exception);
        }
    }

    private void append(StringBuilder canonical, String value) {
        canonical.append(value.length()).append(':').append(value);
    }

    private List<String> cartIds(OrderCheckoutRequest input) {
        return input.getCartItemIds() == null ? List.of() : input.getCartItemIds();
    }

    private String remark(OrderCheckoutRequest input) {
        return input.getRemark() == null ? "" : input.getRemark().trim();
    }

    private OrderVO requireOrder(OrderVO orderVO, String memberId) {
        if (orderVO == null || (memberId != null && !memberId.equals(orderVO.getMemberId()))) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        return orderVO;
    }

    private void decorate(OrderVO orderVO, boolean h5) {
        RefundVO refundVO = refundMapper.byOrder(orderVO.getId(), false);
        if (refundVO != null) {
            orderVO.setRefundStatus(refundVO.getStatus());
            orderVO.setRefundStatusDesc(RefundStatusEnum.valueOf(refundVO.getStatus()).getDesc());
        }
        orderVO.setStatusDesc(options().stream().filter(option -> option.getCode().equals(orderVO.getStatus()))
                .map(OrderOptionVO::getDesc).findFirst().orElse("未知状态"));
        List<OrderItemVO> items = orderMapper.items(orderVO.getId());
        items.forEach(item -> item.setCoverUrl(item.getImageId() == null || "0".equals(item.getImageId()) ? ""
                : "/api/" + (h5 ? "h5" : "admin") + "/order/image/" + item.getId()));
        orderVO.setItems(items);
    }

    private String newId() {
        return Long.toString(IdGenerator.nextId());
    }
}
