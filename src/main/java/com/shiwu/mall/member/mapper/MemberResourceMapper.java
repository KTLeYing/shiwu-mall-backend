package com.shiwu.mall.member.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 在共享数据库按会员串行化购物车地址和结算写入
 */
@Mapper
public interface MemberResourceMapper {

    /**
     * 锁定会员行调用方必须处于事务内并先于资源写操作调用
     */
    @Select("SELECT id FROM shiwu_member_user WHERE id = #{memberId} FOR UPDATE")
    Long lockMember(@Param("memberId") String memberId);
}
