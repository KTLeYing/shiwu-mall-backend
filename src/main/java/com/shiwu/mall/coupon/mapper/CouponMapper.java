package com.shiwu.mall.coupon.mapper;

import java.time.LocalDateTime;
import java.util.List;
import com.shiwu.mall.coupon.dto.request.CouponQueryRequest;
import com.shiwu.mall.coupon.dto.request.CouponSaveRequest;
import com.shiwu.mall.coupon.dto.vo.CouponTemplateVO;
import com.shiwu.mall.coupon.dto.vo.MemberCouponVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 优惠券模板、发放额度与会员券条件状态更新
 */
@Mapper
public interface CouponMapper {

    /**
     * 查询后台模板分页
     */
    List<CouponTemplateVO> page(@Param("input") CouponQueryRequest input, @Param("offset") long offset);

    /**
     * 查询模板总数
     */
    long count(@Param("input") CouponQueryRequest input);

    /**
     * 插入不可变规则模板
     */
    int insertTemplate(@Param("id") String id, @Param("input") CouponSaveRequest input, @Param("operator") String operator);

    /**
     * 查询模板，必要时执行当前读加锁
     */
    CouponTemplateVO template(@Param("id") String id, @Param("lock") boolean lock);

    /**
     * 修改启停并递增版本
     */
    int changeStatus(@Param("id") String id, @Param("status") int status, @Param("operator") String operator);

    /**
     * 读取会员领取中心并附加领取标志
     */
    List<CouponTemplateVO> center(@Param("memberId") String memberId, @Param("now") LocalDateTime now);

    /**
     * 读取会员券与规则展示投影
     */
    List<MemberCouponVO> mine(@Param("memberId") String memberId);

    /**
     * 在父会员锁下查询已发放记录，不锁不存在的间隙
     */
    String issuedId(@Param("templateId") String templateId, @Param("memberId") String memberId);

    /**
     * 原子占用发放额度
     */
    int increaseIssued(@Param("id") String id, @Param("operator") String operator);

    /**
     * 插入会员唯一券
     */
    int insertMember(@Param("id") String id, @Param("templateId") String templateId, @Param("memberId") String memberId, @Param("operator") String operator);

    /**
     * 查询既有会员券，锁查询只锁会员券行
     */
    MemberCouponVO memberCoupon(@Param("id") String id, @Param("memberId") String memberId, @Param("lock") boolean lock);

    /**
     * 将可用券条件锁定到新订单
     */
    int lockForOrder(@Param("id") String id, @Param("memberId") String memberId, @Param("orderId") String orderId);

    /**
     * 生命周期条件核销或释放，订单归属及旧状态必须匹配
     */
    int finish(@Param("id") String id, @Param("memberId") String memberId, @Param("orderId") String orderId, @Param("used") boolean used, @Param("operator") String operator);
}
