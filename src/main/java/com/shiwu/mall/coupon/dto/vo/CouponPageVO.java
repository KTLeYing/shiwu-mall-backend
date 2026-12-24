package com.shiwu.mall.coupon.dto.vo;

import java.util.List;
import lombok.Data;

/**
 * 模板分页结果
 */
@Data
public class CouponPageVO {

    /**
     * 当前页模板
     */
    private List<CouponTemplateVO> records;

    /**
     * 总条数
     */
    private Long total;

    /**
     * 页码
     */
    private Integer page;

    /**
     * 每页条数
     */
    private Integer pageSize;
}
