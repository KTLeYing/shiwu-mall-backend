package com.shiwu.mall.member.dto.vo;

import java.util.List;
import lombok.Data;

/**
 * 后台会员分页结果
 */
@Data
public class MemberPageVO {

    /**
     * 当前页会员信息
     */
    private List<MemberManagementVO> records;

    /**
     * 满足筛选条件的会员总数
     */
    private long total;

    /**
     * 当前页码
     */
    private int page;

    /**
     * 每页条数
     */
    private int pageSize;
}
