package com.shiwu.mall.review.dto.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台评价记录安全投影
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminReviewVO extends ReviewVO {

    /**
     * 归属会员标识，以字符串返回
     */
    private String memberId;
}

