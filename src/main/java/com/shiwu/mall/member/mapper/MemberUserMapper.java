package com.shiwu.mall.member.mapper;

import com.shiwu.mall.member.entity.MemberUser;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作会员账号数据库记录
 */
@Mapper
public interface MemberUserMapper extends BaseMapper<MemberUser> {

}
