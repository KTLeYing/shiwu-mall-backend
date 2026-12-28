package com.shiwu.mall.member.mapper;

import com.shiwu.mall.member.entity.MemberUser;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 账号安全使用会员父行锁和独立已验证邮箱唯一约束
 */
@Mapper
public interface MemberSecurityMapper {

    /**
     * 查询最新安全字段
     */
    @Select("SELECT id,username,email,password_hash,status,auth_version,contact_version FROM shiwu_member_user WHERE id=#{id}")
    MemberUser current(@Param("id") String id);

    /**
     * 锁定会员父行，与联系资料修改共用一致性边界
     */
    @Select("SELECT id,username,email,password_hash,status,auth_version,contact_version FROM shiwu_member_user WHERE id=#{id} FOR UPDATE")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    MemberUser lock(@Param("id") String id);

    /**
     * 根据规范化用户名定位账号，不掩盖数据库异常
     */
    @Select("SELECT id FROM shiwu_member_user WHERE username=#{username}")
    String findId(@Param("username") String username);

    /**
     * 读取已有邮箱绑定，不锁定不存在的唯一键
     */
    @Select("SELECT verified_email FROM shiwu_member_verified_email WHERE member_id=#{id}")
    String verifiedEmail(@Param("id") String id);

    /**
     * 删除邮箱验证绑定，必须已持有会员父行锁
     */
    @Delete("DELETE FROM shiwu_member_verified_email WHERE member_id=#{id}")
    int revoke(@Param("id") String id);

    /**
     * 由双唯一索引约束会员与验证邮箱
     */
    @Insert("INSERT INTO shiwu_member_verified_email(id,member_id,verified_email,create_by,update_by) VALUES(#{bindingId},#{memberId},#{email},#{memberId},#{memberId})")
    int bind(@Param("bindingId") Long bindingId, @Param("memberId") String memberId, @Param("email") String email);

    /**
     * 密码及认证版本同事务更新，已有会话在下一请求失效
     */
    @Update("UPDATE shiwu_member_user SET password_hash=#{hash},auth_version=auth_version+1,update_time=CURRENT_TIMESTAMP,update_by=#{id} WHERE id=#{id} AND auth_version=#{version}")
    int changePassword(@Param("id") String id, @Param("hash") String hash, @Param("version") Long version);
}
