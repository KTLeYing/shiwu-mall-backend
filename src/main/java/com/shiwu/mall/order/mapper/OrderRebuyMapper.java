package com.shiwu.mall.order.mapper;

import com.shiwu.mall.order.entity.OrderRebuy;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 在会员锁内读取和保存整单复购结果
 */
@Mapper
public interface OrderRebuyMapper {

    /**
     * 当前读幂等结果，避免等待会员锁后读到旧事务快照
     */
    @Select("SELECT order_id AS orderId,result_json AS resultJson FROM shiwu_order_rebuy "
            + "WHERE member_id=#{memberId} AND request_key=#{requestKey} FOR UPDATE")
    OrderRebuy byRequest(@Param("memberId") String memberId, @Param("requestKey") String requestKey);

    /**
     * 与购物车变更同事务保存首次逐项结果
     */
    @Insert("INSERT INTO shiwu_order_rebuy (id,member_id,request_key,order_id,result_json,create_by,update_by) "
            + "VALUES (#{id},#{memberId},#{requestKey},#{orderId},#{resultJson},#{memberId},#{memberId})")
    int insert(@Param("id") String id, @Param("memberId") String memberId, @Param("requestKey") String requestKey,
            @Param("orderId") String orderId, @Param("resultJson") String resultJson);
}
