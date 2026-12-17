package com.shiwu.mall.admin.mapper;

import com.shiwu.mall.admin.entity.AdminUser;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作管理员账号数据库记录
 */
@Mapper
public interface AdminUserMapper extends BaseMapper<AdminUser> {

}
