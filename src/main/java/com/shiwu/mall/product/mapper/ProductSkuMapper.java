package com.shiwu.mall.product.mapper;

import java.util.List;

import com.shiwu.mall.product.dto.vo.ProductSkuVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 维护商品规格独立行和稳定加锁顺序
 */
@Mapper
public interface ProductSkuMapper {

    /**
     * 查询全部规格，编辑时在商品锁后按主键加锁
     */
    List<ProductSkuVO> list(@Param("productId") String productId, @Param("locked") boolean locked);

    /**
     * 写入一个不可变组合
     */
    int insert(@Param("productId") String productId, @Param("sku") ProductSkuVO sku, @Param("operator") String operator);

    /**
     * 更新价格、可用库存与状态，保护预占和总库存上界
     */
    int update(@Param("productId") String productId, @Param("sku") ProductSkuVO sku, @Param("operator") String operator);
}
