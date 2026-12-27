package com.shiwu.mall.member.mapper;

import com.shiwu.mall.member.entity.MemberAvatar;
import com.shiwu.mall.member.entity.MemberUser;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 按会员父行锁维护资料和唯一的当前头像
 */
@Mapper
public interface MemberProfileMapper {

    /**
     * 锁定父行并读取数据库最新资料，不复用会话昵称快照
     */
    @Select("SELECT id,username,nickname,member_no AS memberNo,profile_version AS profileVersion FROM shiwu_member_user WHERE id=#{memberId} FOR UPDATE")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    MemberUser lock(@Param("memberId") String memberId);

    /**
     * 仅对尚未编号的历史会员条件补号
     */
    @Update("UPDATE shiwu_member_user SET member_no=#{memberNo},update_time=CURRENT_TIMESTAMP,update_by=#{memberId} WHERE id=#{memberId} AND (member_no IS NULL OR member_no='')")
    int assignNumber(@Param("memberId") String memberId, @Param("memberNo") String memberNo);

    /**
     * 条件更新资料版本且保留认证版本
     */
    @Update("UPDATE shiwu_member_user SET nickname=#{nickname},profile_version=COALESCE(profile_version,0)+1,update_time=CURRENT_TIMESTAMP,update_by=#{memberId} WHERE id=#{memberId} AND COALESCE(profile_version,0)=#{version}")
    int save(@Param("memberId") String memberId, @Param("nickname") String nickname, @Param("version") int version);

    /**
     * 查询本人头像是否存在，不加载图片内容
     */
    @Select("SELECT COUNT(*) FROM shiwu_member_avatar WHERE member_id=#{memberId}")
    int avatarCount(@Param("memberId") String memberId);

    /**
     * 读取本人当前头像
     */
    @Select("SELECT content_type AS contentType,content FROM shiwu_member_avatar WHERE member_id=#{memberId}")
    MemberAvatar avatar(@Param("memberId") String memberId);

    /**
     * 父行锁下删除本人的旧头像
     */
    @Delete("DELETE FROM shiwu_member_avatar WHERE member_id=#{memberId}")
    int deleteAvatar(@Param("memberId") String memberId);

    /**
     * 父行锁下首次保存安全头像
     */
    @Insert("INSERT INTO shiwu_member_avatar(id,member_id,content_type,content,create_by,update_by) VALUES(#{id},#{memberId},#{avatar.contentType},#{avatar.content},#{memberId},#{memberId})")
    int insertAvatar(@Param("id") long id, @Param("memberId") String memberId, @Param("avatar") MemberAvatar avatar);

    /**
     * 父行锁下覆盖当前头像并保留创建审计字段
     */
    @Update("UPDATE shiwu_member_avatar SET content_type=#{avatar.contentType},content=#{avatar.content},update_time=CURRENT_TIMESTAMP,update_by=#{memberId} WHERE member_id=#{memberId}")
    int updateAvatar(@Param("memberId") String memberId, @Param("avatar") MemberAvatar avatar);
}
