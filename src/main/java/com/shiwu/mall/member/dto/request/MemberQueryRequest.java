package com.shiwu.mall.member.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台会员分页和筛选参数
 */
@Data
public class MemberQueryRequest {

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

    /**
     * 用户名或昵称的字面量关键词
     */
    @Size(max = 64)
    private String keyword = "";

    /**
     * 会员状态，1：启用，0：禁用，空值不筛选
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
