package com.shiwu.mall.member.mapper;

import java.util.List;

import com.shiwu.mall.member.entity.MemberEngagement;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 维护按会员隔离的收藏与浏览数据库访问
 */
@Mapper
public interface MemberEngagementMapper {

    /**
     * 查询当前会员商品记录，会员锁内用于幂等判断
     */
    MemberEngagement find(@Param("memberId") String memberId, @Param("productId") String productId,
            @Param("history") boolean history);

    /**
     * 统计当前会员记录总数
     */
    long count(@Param("memberId") String memberId, @Param("history") boolean history);

    /**
     * 稳定分页查询会员记录
     */
    List<MemberEngagement> page(@Param("memberId") String memberId, @Param("history") boolean history,
            @Param("offset") long offset, @Param("pageSize") int pageSize);

    /**
     * 写入商品快照与审计信息
     */
    int insert(@Param("item") MemberEngagement item, @Param("history") boolean history);

    /**
     * 会员锁内刷新已有浏览时间和商品快照
     */
    int revisit(@Param("item") MemberEngagement item);

    /**
     * 幂等删除当前会员指定商品记录
     */
    int remove(@Param("memberId") String memberId, @Param("productId") String productId,
            @Param("history") boolean history);

    /**
     * 查询超出最近一百条的记录，时间相同时按 ID 稳定排序
     */
    List<String> overflow(@Param("memberId") String memberId);

    /**
     * 按会员和记录标识删除裁剪项
     */
    int removeBrowse(@Param("memberId") String memberId, @Param("id") String id);

    /**
     * 幂等清空当前会员浏览记录
     */
    int clearHistory(@Param("memberId") String memberId);
}
