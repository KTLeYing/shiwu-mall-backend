package com.shiwu.mall.inventory.mapper;

import java.util.List;

import com.shiwu.mall.inventory.dto.request.InventoryQueryRequest;
import com.shiwu.mall.inventory.dto.vo.*;
import com.shiwu.mall.inventory.entity.InventoryReservation;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.product.dto.vo.ProductVO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * inventory数据库访问与条件更新
 */
@Mapper
public interface InventoryMapper {

    /**
     * 回补已确认库存，保护可用与预占库存总量的整数上界
     */
    int refundStock(@Param("skuId") String skuId, @Param("quantity") int quantity, @Param("operator") String operator);

    /**
     * 仅已确认预占可进入退款终态
     */
    int refundReservation(@Param("id") String id, @Param("operator") String operator);

    /**
     * 在持锁后读取当前商品与价格快照
     */
    ProductVO snapshot(@Param("skuId") String skuId);

    /**
     * 查找规格所属商品
     */
    String productId(@Param("skuId") String skuId);

    /**
     * 锁定规格行
     */
    InventoryVO lockSku(@Param("skuId") String skuId);

    /**
     * 条件预占可用库存
     */
    int reserve(@Param("skuId") String skuId, @Param("quantity") int quantity, @Param("operator") String operator);

    /**
     * 确认或释放预占库存
     */
    int settle(@Param("skuId") String skuId, @Param("quantity") int quantity, @Param("release") boolean release, @Param("operator") String operator);

    /**
     * 调整可用库存并保护整数边界
     */
    int adjust(@Param("skuId") String skuId, @Param("quantity") int quantity, @Param("operator") String operator);

    /**
     * 保存预占行
     */
    int insertReservation(@Param("id") String id, @Param("orderId") String orderId, @Param("item") OrderItemVO item, @Param("operator") String operator);

    /**
     * 读取并锁定订单预占行
     */
    List<InventoryReservation> reservations(@Param("orderId") String orderId);

    /**
     * 在订单行锁保护下读取不可变规格集合，避免提前持有预占索引范围锁
     */
    List<InventoryReservation> reservationSnapshot(@Param("orderId") String orderId);

    /**
     * 条件更新预占状态
     */
    int reservationStatus(@Param("id") String id, @Param("status") String status, @Param("operator") String operator);

    /**
     * 写入库存流水
     */
    int insertLog(@Param("id") String id, @Param("skuId") String skuId, @Param("orderId") String orderId, @Param("action") String action, @Param("quantity") int quantity, @Param("reason") String reason, @Param("operator") String operator);

    /**
     * 分页读取库存
     */
    List<InventoryVO> page(@Param("input") InventoryQueryRequest input, @Param("offset") long offset);

    /**
     * 读取库存总数
     */
    long count(@Param("input") InventoryQueryRequest input);

    /**
     * 分页读取流水
     */
    List<InventoryLogVO> logs(@Param("input") InventoryQueryRequest input, @Param("offset") long offset);

    /**
     * 读取流水总数
     */
    long logCount(@Param("input") InventoryQueryRequest input);

}
