package com.shiwu.mall.cart.dto.vo;

import lombok.Data;
import java.util.List;
/**
 * 返回购物车列表和有效已选商品汇总
 */
@Data
public class CartVO {

    /**
     * 购物车条目
     */
    private List<CartItemVO> items;

    /**
     * 有效已选金额单位分
     */
    private long selectedAmount;

    /**
     * 有效已选数量
     */
    private int selectedQuantity;

    /**
     * 全部条目商品数量
     */
    private int totalQuantity;

}
