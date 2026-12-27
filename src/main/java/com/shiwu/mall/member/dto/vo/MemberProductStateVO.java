package com.shiwu.mall.member.dto.vo;

import lombok.Data;

/**
 * 当前会员商品收藏状态
 */
@Data
public class MemberProductStateVO {

    /**
     * 是否已收藏
     */
    private Boolean favorited;
}
