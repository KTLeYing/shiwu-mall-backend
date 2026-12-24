package com.shiwu.mall.refund.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import com.shiwu.mall.refund.dto.request.RefundQueryRequest;
import com.shiwu.mall.refund.dto.vo.*;

/**
 * 售后记录、行锁与历史操作数据库访问
 */
@Mapper
public interface RefundMapper {

    /**
     * 获取售后所属订单，调用方随后按订单与售后顺序加锁
     */
    String orderId(@Param("id") String id);

    /**
     * 订单锁保护下读取售后，可选择当前读行锁
     */
    RefundVO byOrder(@Param("orderId") String orderId, @Param("locked") boolean locked);

    /**
     * 新建唯一订单售后记录
     */
    int insert(@Param("item") RefundVO item, @Param("operator") String operator);

    /**
     * 拒绝后重新申请，保留原有操作历史
     */
    int reapply(@Param("id") String id, @Param("reason") String reason, @Param("operator") String operator);

    /**
     * 条件保存待审核单的审核结果
     */
    int review(@Param("id") String id, @Param("version") int version, @Param("status") String status, @Param("reason") String reason, @Param("operator") String operator);

    /**
     * 追加售后操作记录
     */
    int operation(@Param("id") String id, @Param("refundId") String refundId, @Param("action") String action, @Param("description") String description, @Param("operator") String operator);

    /**
     * 按稳定顺序读取操作历史
     */
    List<RefundOperationVO> operations(@Param("id") String id);

    /**
     * 按条件分页查询
     */
    List<RefundVO> page(@Param("input") RefundQueryRequest input, @Param("offset") long offset);

    /**
     * 查询总数
     */
    long count(@Param("input") RefundQueryRequest input);
}
