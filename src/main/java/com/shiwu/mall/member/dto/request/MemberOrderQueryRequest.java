package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 会员关联订单仅接受分页，会员归属由后端固定
 */
@Data
public class MemberOrderQueryRequest {

    /**
     * 页码，从一开始，上限一百万
     */
    @NotNull
    @Min(1)
    @Max(1000000)
    private Integer page = 1;

    /**
     * 每页条数，最大一百
     */
    @NotNull
    @Min(1)
    @Max(100)
    private Integer pageSize = 20;
}
