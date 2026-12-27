package com.shiwu.mall.member.dto.vo;

import java.util.List;

import lombok.Data;

/**
 * 会员收藏和浏览分页信息
 */
@Data
public class MemberEngagementPageVO {

    /**
     * 当前页商品记录
     */
    private List<MemberEngagementVO> records;

    /**
     * 符合条件的记录总数
     */
    private Long total;

    /**
     * 当前页码
     */
    private Integer page;

    /**
     * 每页条数
     */
    private Integer pageSize;
}
