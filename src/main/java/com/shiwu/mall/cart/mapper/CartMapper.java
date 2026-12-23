package com.shiwu.mall.cart.mapper;

import java.util.List;
import com.shiwu.mall.cart.dto.vo.CartItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 维护会员范围的购物车数据库操作
 */
@Mapper
public interface CartMapper {

    /**
     * 稳定排序查询会员购物车最多一百项
     */
    List<CartItemVO> list(@Param("memberId") String memberId);

    /**
     * 查找规格所属商品
     */
    String productId(@Param("skuId") String skuId);

    /**
     * 查询会员购物车已有相同规格条目
     */
    CartItemVO bySku(@Param("memberId") String memberId, @Param("skuId") String skuId);

    /**
     * 写入购物车条目
     */
    int insert(@Param("id") String id, @Param("memberId") String memberId, @Param("productId") String productId,
            @Param("skuId") String skuId, @Param("quantity") int quantity);

    /**
     * 按会员和版本更新购买数量
     */
    int update(@Param("memberId") String memberId, @Param("id") String id,
            @Param("quantity") int quantity, @Param("version") Integer version);

    /**
     * 批量修改选中状态并增加编辑版本
     */
    int select(@Param("memberId") String memberId, @Param("ids") List<String> ids, @Param("selected") boolean selected);

    /**
     * 批量删除会员自己的条目
     */
    int remove(@Param("memberId") String memberId, @Param("ids") List<String> ids);
}
