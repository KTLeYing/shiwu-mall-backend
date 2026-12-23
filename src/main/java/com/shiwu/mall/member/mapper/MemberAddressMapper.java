package com.shiwu.mall.member.mapper;

import java.util.List;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.dto.vo.AddressVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 统一维护会员收货地址数据库操作
 */
@Mapper
public interface MemberAddressMapper {

    /**
     * 查询会员地址并优先返回默认地址
     */
    List<AddressVO> list(@Param("memberId") String memberId);

    /**
     * 查询属于当前会员的地址
     */
    AddressVO owned(@Param("memberId") String memberId, @Param("id") String id);

    /**
     * 写入新地址
     */
    int insert(@Param("memberId") String memberId, @Param("id") String id, @Param("input") MemberAddressSaveRequest input);

    /**
     * 按版本更新地址
     */
    int update(@Param("memberId") String memberId, @Param("input") MemberAddressSaveRequest input);

    /**
     * 清除其他地址默认状态并增加版本
     */
    int clearDefault(@Param("memberId") String memberId, @Param("excludeId") String excludeId);

    /**
     * 将指定版本地址设为默认
     */
    int makeDefault(@Param("memberId") String memberId, @Param("id") String id, @Param("version") Integer version);

    /**
     * 按版本删除当前会员地址
     */
    int delete(@Param("memberId") String memberId, @Param("id") String id, @Param("version") Integer version);
}
