package com.shiwu.mall.review.mapper;

import java.util.List;

import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.vo.AdminReviewVO;
import com.shiwu.mall.review.dto.vo.PublicReviewVO;
import com.shiwu.mall.review.dto.vo.ReviewVO;
import com.shiwu.mall.review.entity.ReviewRecord;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 商品评价持久化及安全字段投影，缺失评价不执行范围锁
 */
@Mapper
public interface ReviewMapper {

    /**
     * 父订单已锁定后读取唯一明细评价
     */
    ReviewRecord byItem(@Param("orderItemId") String orderItemId);

    /**
     * 锁定已有评价供后台版本决策
     */
    ReviewRecord locked(@Param("id") String id);

    /**
     * 读取会员昵称快照来源，不读取认证数据
     */
    @Select("SELECT nickname FROM shiwu_member_user WHERE id=#{memberId}")
    String nickname(@Param("memberId") String memberId);

    /**
     * 插入评价及商品规格昵称快照
     */
    int insert(@Param("item") ReviewRecord item);

    /**
     * 本人评价分页，不返回管理原因
     */
    List<ReviewVO> mine(@Param("memberId") String memberId, @Param("offset") long offset, @Param("limit") int limit);

    /**
     * 统计本人全部历史评价
     */
    long mineCount(@Param("memberId") String memberId);

    /**
     * 公开展示评价专用投影
     */
    List<PublicReviewVO> publicPage(@Param("productId") String productId, @Param("offset") long offset, @Param("limit") int limit);

    /**
     * 统计当前展示评价
     */
    long publicCount(@Param("productId") String productId);

    /**
     * 聚合当前展示评价平均星数，空为零
     */
    double average(@Param("productId") String productId);

    /**
     * 后台评价分页，不返回管理原因
     */
    List<AdminReviewVO> page(@Param("input") ReviewQueryRequest input, @Param("offset") long offset);

    /**
     * 后台评价筛选总数
     */
    long count(@Param("input") ReviewQueryRequest input);

    /**
     * 版本条件更新展示状态及管理原因
     */
    int moderate(@Param("id") String id, @Param("version") int version, @Param("status") String status,
            @Param("reason") String reason, @Param("operator") String operator);

    /**
     * 版本条件更新纯文本回复
     */
    int reply(@Param("id") String id, @Param("version") int version, @Param("reply") String reply,
            @Param("operator") String operator);
}
