package com.shiwu.mall.member.mapper;

import com.shiwu.mall.member.dto.request.MemberContactSaveRequest;
import com.shiwu.mall.member.entity.MemberUser;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 以会员父行锁维护独立联系资料版本
 */
@Mapper
public interface MemberContactMapper {

    /**
     * 读取本人最新资料
     */
    @Select("SELECT id,email,phone,gender,birthday,email_notification_enabled,contact_version,status FROM shiwu_member_user WHERE id=#{id}")
    MemberUser current(@Param("id") String id);

    /**
     * 锁定会员父行
     */
    @Select("SELECT id,email,phone,gender,birthday,email_notification_enabled,contact_version,status FROM shiwu_member_user WHERE id=#{id} FOR UPDATE")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    MemberUser lock(@Param("id") String id);

    /**
     * 更新联系方式，不修改资料及认证版本
     */
    @Update("UPDATE shiwu_member_user SET email=#{input.email},phone=#{input.phone},gender=#{input.gender},birthday=#{input.birthday},email_notification_enabled=#{input.emailNotificationEnabled},contact_version=COALESCE(contact_version,0)+1,update_time=CURRENT_TIMESTAMP,update_by=#{id} WHERE id=#{id} AND COALESCE(contact_version,0)=#{input.contactVersion}")
    int save(@Param("id") String id, @Param("input") MemberContactSaveRequest input);
}
