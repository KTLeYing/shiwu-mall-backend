package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 会员收藏和浏览分页请求
 */
@Data
public class MemberEngagementQueryRequest {

    /**
     * 页码，从一开始
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页条数，最多一百
     */
    @NotNull
    @Min(1)
    @Max(100)
    private Integer pageSize = 10;
}
