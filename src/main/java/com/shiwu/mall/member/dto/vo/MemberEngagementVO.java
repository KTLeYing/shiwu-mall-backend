package com.shiwu.mall.member.dto.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 收藏和最近浏览商品展示信息
 */
@Data
public class MemberEngagementVO {

    /**
     * 商品 ID，以字符串返回
     */
    private String productId;

    /**
     * 有效商品当前名称，失效商品保留快照名称
     */
    private String name;

    /**
     * 经过公开引用授权的封面地址
     */
    private String coverUrl;

    /**
     * 当前售价，单位分，失效商品为零
     */
    private Integer price;

    /**
     * 商品是否公开可浏览，不以库存判断
     */
    private Boolean valid;

    /**
     * 失效原因，有效商品为空字符串
     */
    private String invalidReason;

    /**
     * 最近浏览的 UTC 时间，收藏列表为空
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime visitedTime;

    /**
     * 创建记录的 UTC 时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 最后更新的 UTC 时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
