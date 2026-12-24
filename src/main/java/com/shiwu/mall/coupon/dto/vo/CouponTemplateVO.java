package com.shiwu.mall.coupon.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 优惠券模板及领取中心投影
 */
@Data
public class CouponTemplateVO {

    /**
     * 标识，以字符串返回
     */
    private String id;

    /**
     * 优惠券名称
     */
    private String name;

    /**
     * 满减门槛，单位分
     */
    private Long thresholdAmount;

    /**
     * 减免金额，单位分
     */
    private Long discountAmount;

    /**
     * 开始时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    /**
     * 结束时间，UTC，不含此刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /**
     * 可发放总量
     */
    private Integer totalCount;

    /**
     * 已发放数量
     */
    private Integer issuedCount;

    /**
     * 状态，1启用0禁用
     */
    private Integer status;

    /**
     * 状态中文说明
     */
    private String statusDesc;

    /**
     * 模板变更版本
     */
    private Integer version;

    /**
     * 当前会员是否已领取
     */
    private Boolean claimed;

    /**
     * 创建时间，数据库UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 更新时间，数据库UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
