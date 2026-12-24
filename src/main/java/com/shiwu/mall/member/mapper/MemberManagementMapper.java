package com.shiwu.mall.member.mapper;

import java.util.List;
import com.shiwu.mall.member.dto.request.MemberQueryRequest;
import com.shiwu.mall.member.dto.vo.MemberManagementVO;
import com.shiwu.mall.member.entity.MemberUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 查询后台会员最小投影并锁定状态变更
 */
@Mapper
public interface MemberManagementMapper {

    /**
     * 分页读取会员及独立订单聚合
     */
    List<MemberManagementVO> page(@Param("input") MemberQueryRequest input, @Param("offset") long offset);

    /**
     * 查询筛选后的会员总数
     */
    long count(@Param("input") MemberQueryRequest input);

    /**
     * 查询单个会员最小信息及统计
     */
    MemberManagementVO detail(@Param("id") String id);

    /**
     * 在事务内锁定会员状态与认证版本，不读取密码
     */
    MemberUser lock(@Param("id") String id);

    /**
     * 调用方已锁会员，状态与认证版本在同一次更新维护
     */
    int changeStatus(@Param("id") String id, @Param("status") int status, @Param("operator") String operator);
}
