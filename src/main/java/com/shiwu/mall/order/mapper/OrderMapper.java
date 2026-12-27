package com.shiwu.mall.order.mapper;

import java.util.List;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.vo.OrderExportRowVO;
import com.shiwu.mall.order.dto.vo.OrderItemVO;
import com.shiwu.mall.order.dto.vo.OrderOperationVO;
import com.shiwu.mall.order.dto.vo.OrderVO;

/**
 * order数据库访问与条件更新
 */
@Mapper
public interface OrderMapper {

    /**
     * 按会员幂等键读取已提交订单
     */
    OrderVO byRequest(@Param("memberId") String memberId, @Param("requestKey") String requestKey);

    /**
     * 读取订单或加共享状态决策行锁
     */
    OrderVO detail(@Param("id") String id, @Param("lock") boolean lock);

    /**
     * 分页查询
     */
    List<OrderVO> page(@Param("input") OrderQueryRequest input, @Param("owner") String owner, @Param("offset") long offset);

    /**
     * 查询记录数
     */
    long count(@Param("input") OrderQueryRequest input, @Param("owner") String owner);

    /**
     * 复用订单筛选条件读取非敏感导出投影
     */
    List<OrderExportRowVO> exportRows(@Param("input") OrderQueryRequest input, @Param("owner") String owner,
            @Param("limit") int limit);

    /**
     * 写入订单地址金额快照
     */
    int insert(@Param("order") OrderVO order, @Param("operator") String operator);

    /**
     * 写入商品快照
     */
    int insertItem(@Param("orderId") String orderId, @Param("item") OrderItemVO item, @Param("operator") String operator);

    /**
     * 读取商品快照
     */
    List<OrderItemVO> items(@Param("orderId") String orderId);

    /**
     * 读取操作历史
     */
    List<OrderOperationVO> operations(@Param("orderId") String orderId);

    /**
     * 读取订单行所属订单
     */
    String itemOrderId(@Param("itemId") String itemId);

    /**
     * 条件更新状态，调用者必须先锁订单
     */
    int changeStatus(@Param("id") String id, @Param("expected") String expected, @Param("status") String status, @Param("operator") String operator);

    /**
     * 更新支付时间和审计字段，调用者已锁订单且完成状态转换
     */
    int markPaid(@Param("id") String id, @Param("time") LocalDateTime time, @Param("operator") String operator);

    /**
     * 更新物流快照、发货时间和审计字段
     */
    int markShipped(@Param("id") String id, @Param("carrier") String carrier, @Param("trackingNo") String trackingNo,
            @Param("time") LocalDateTime time, @Param("operator") String operator);

    /**
     * 更新收货时间和审计字段
     */
    int markReceived(@Param("id") String id, @Param("time") LocalDateTime time, @Param("operator") String operator);

    /**
     * 普通读取最早到期待支付订单，固定上限一百单
     */
    List<String> expiredIds(@Param("now") LocalDateTime now);

    /**
     * 写入状态操作日志
     */
    int insertOperation(@Param("id") String id, @Param("orderId") String orderId, @Param("action") String action, @Param("description") String description, @Param("operator") String operator);

}
